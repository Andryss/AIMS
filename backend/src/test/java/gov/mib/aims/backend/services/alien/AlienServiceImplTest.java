package gov.mib.aims.backend.services.alien;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.repository.AlienRepository;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.mapping.AlienMapper;
import gov.mib.aims.backend.services.validation.AttachmentValidator;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инопланетянами")
@DisplayName("Тестирование класса AlienServiceImpl")
class AlienServiceImplTest extends BaseFunctionalTest {
    @Mock private AlienMapper mapper;
    @Mock private AlienRepository aliens;
    @Mock private ObjectMapperWrapper json;
    @Mock private AttachmentValidator attachments;
    @InjectMocks private AlienServiceImpl service;

    @Test
    @DisplayName("Создание вида нормализует текст и сохраняет проверенные фотографии")
    void createsNormalizedAlien() {
        // Подготовка запроса и ответа сохранения.
        var request = new SaveAlienRequest().name("  Серый  ").description("  Высокий  ").threatLevel(4).photoFileIds(List.of(101L));
        when(aliens.save(any())).thenAnswer(call -> call.getArgument(0));
        var mapped = new AlienResponse().id(100L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        snapshot("Запрос вида", request);
        // Действие.
        var response = Allure.step("Создать вид инопланетянина", () -> service.create(request));
        // Проверка сохраняемого вида и ответа.
        var captured = org.mockito.ArgumentCaptor.forClass(AlienEntity.class);
        verify(aliens).save(captured.capture());
        verify(attachments).assertDistinctWithinLimit(List.of(101L), 20, "Укажите до 20 разных фотографий");
        equal("Сравнить имя вида с ожидаемым результатом", "Серый", captured.getValue().getName());
        equal("Сравнить описание вида с ожидаемым результатом", "Высокий", captured.getValue().getDescription());
        equal("Сравнить угрозу вида с ожидаемым результатом", (short) 4, captured.getValue().getThreatLevel());
        equal("Сравнить фотографии вида с ожидаемым результатом", List.of(101L), captured.getValue().getPhotoFileIds());
        equal("Сравнить ответ создания с ожидаемым результатом", mapped, response);
    }

    @Test
    @DisplayName("Обновление вида передаёт сериализованные фото и возвращает перечитанные данные")
    void updatesAlien() {
        // Подготовка результата обновления и перечитывания.
        var request = new SaveAlienRequest().name("  Серый ").description("  Описание ").threatLevel(5).photoFileIds(List.of(101L));
        when(json.writeValueAsStringOrThrow(List.of(101L))).thenReturn("[101]");
        when(aliens.updateDetails(100L, "Серый", "Описание", (short) 5, "[101]")).thenReturn(1);
        var saved = AlienEntity.builder().id(100L).name("Серый").build();
        when(aliens.findById(100L)).thenReturn(Optional.of(saved));
        var mapped = new AlienResponse().id(100L);
        when(mapper.toResponse(saved)).thenReturn(mapped);
        // Действие.
        var response = Allure.step("Обновить вид", () -> service.update(100L, request));
        // Проверка результата и набора фотографий.
        equal("Сравнить ответ обновления с ожидаемым результатом", mapped, response);
        verify(attachments).assertDistinctWithinLimit(List.of(101L), 20, "Укажите до 20 разных фотографий");
        verify(mapper).toResponse(saved);
    }

    @Test
    @DisplayName("Отсутствующий вид отклоняет обновление без перечитывания")
    void rejectsMissingAlienUpdate() {
        // Подготовка запроса без изменения фотографий.
        var request = new SaveAlienRequest().name("Серый").description("Описание").threatLevel(5).photoFileIds(null);
        // Действие.
        var error = Allure.step("Обновить отсутствующий вид", () -> assertThrows(BaseException.class,
                () -> service.update(100L, request)));
        // Проверка отсутствия перечитывания и изменения фото.
        equal("Сравнить причину отказа с ожидаемым результатом", "alien.not_found", error.getMessage());
        verify(aliens).updateDetails(100L, "Серый", "Описание", (short) 5, null);
        verify(aliens, never()).findById(any());
        verifyNoInteractions(json, attachments, mapper);
    }

    @Test
    @DisplayName("Список и поиск приводят запрос к нижнему регистру и используют разные размеры страниц")
    void listsAndSearches() {
        // Подготовка страницы справочника.
        var entity = AlienEntity.builder().id(100L).build();
        Page<AlienEntity> page = new PageImpl<>(List.of(entity));
        when(aliens.search("сер", PageRequest.of(1, 5))).thenReturn(page);
        when(aliens.search("сер", PageRequest.of(0, 20))).thenReturn(page);
        var list = new AlienListResponse();
        var item = new AlienResponse().id(100L);
        when(mapper.toListResponse(page)).thenReturn(list);
        when(mapper.toResponse(entity)).thenReturn(item);
        // Действие.
        var listed = Allure.step("Прочитать страницу справочника", () -> service.list(" СЕР ", 1, 5));
        var found = Allure.step("Найти виды", () -> service.search(" СЕР "));
        // Проверка результатов обоих вариантов чтения.
        equal("Сравнить страницу справочника с ожидаемым результатом", list, listed);
        equal("Сравнить найденный вид с ожидаемым результатом", List.of(item), found.getItems());
    }

    @Test
    @DisplayName("Чтение вида возвращает данные, отсутствие вида и пустой поиск отклоняются")
    void readsAndRejectsAbsentData() {
        // Подготовка существующего вида.
        var entity = AlienEntity.builder().id(100L).build();
        var mapped = new AlienResponse().id(100L);
        when(aliens.findById(100L)).thenReturn(Optional.of(entity));
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var response = Allure.step("Прочитать вид", () -> service.getById(100L));
        var missing = Allure.step("Прочитать отсутствующий вид", () -> assertThrows(BaseException.class, () -> service.getById(99L)));
        var empty = Allure.step("Найти по пустому запросу", () -> assertThrows(BaseException.class, () -> service.search(" ")));
        // Проверка результата и ошибок.
        equal("Сравнить ответ вида с ожидаемым результатом", mapped, response);
        equal("Сравнить причину отсутствия вида с ожидаемым результатом", "alien.not_found", missing.getMessage());
        equal("Сравнить причину пустого запроса с ожидаемым результатом", "validation.error", empty.getMessage());
    }
}
