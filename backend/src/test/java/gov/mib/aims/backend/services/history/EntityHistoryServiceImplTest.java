package gov.mib.aims.backend.services.history;

import gov.mib.aims.backend.entity.EntityHistoryEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.repository.EntityHistoryRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("История изменений")
@DisplayName("Тестирование класса EntityHistoryServiceImpl")
class EntityHistoryServiceImplTest extends BaseFunctionalTest {
    @Mock private EntityHistoryRepository repository;
    @Mock private ObjectMapperWrapper mapper;
    @Mock private CurrentUserService currentUser;
    @Mock private ChronoService time;
    @InjectMocks private EntityHistoryServiceImpl service;

    @Test
    @DisplayName("Снимок сохраняется с типом сущности, текущим автором и временем")
    void recordsCurrentAuthor() {
        // Подготовка снимка и фиксированного времени.
        var state = Map.of("status", "DRAFT");
        var now = java.time.Instant.parse("2026-11-24T09:00:00Z");
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        when(mapper.writeValueAsStringOrThrow(state)).thenReturn("serialized");
        when(time.now()).thenReturn(now);
        snapshot("Состояние для аудита", state);
        // Действие.
        Allure.step("Записать изменение от текущего пользователя", () -> service.recordChange(EntityType.INCIDENT, 42L, state));
        // Проверка сохранённой записи.
        var captured = org.mockito.ArgumentCaptor.forClass(EntityHistoryEntity.class);
        verify(repository).save(captured.capture());
        var saved = captured.getValue();
        equal("Сравнить тип сущности с ожидаемым результатом", EntityType.INCIDENT, saved.getEntityType());
        equal("Сравнить идентификатор сущности с ожидаемым результатом", 42L, saved.getEntityId());
        equal("Сравнить автора изменения с ожидаемым результатом", 7L, saved.getChangedByUserId());
        equal("Сравнить время изменения с ожидаемым результатом", now, saved.getChangedAt());
        equal("Сравнить сериализованный снимок с ожидаемым результатом", "serialized", saved.getSnapshot());
    }

    @Test
    @DisplayName("Явный автор сохраняется без чтения текущего пользователя")
    void recordsExplicitAuthor() {
        // Подготовка исходных данных.
        when(mapper.writeValueAsStringOrThrow("state")).thenReturn("json");
        // Действие.
        Allure.step("Записать изменение от явного автора", () -> service.recordChange(EntityType.INCIDENT, 42L, "state", 8L));
        // Проверка автора и отсутствия подмены текущим пользователем.
        var captured = org.mockito.ArgumentCaptor.forClass(EntityHistoryEntity.class);
        verify(repository).save(captured.capture());
        equal("Сравнить явного автора с ожидаемым результатом", 8L, captured.getValue().getChangedByUserId());
        verifyNoInteractions(currentUser);
    }

    @Test
    @DisplayName("Неполные данные аудита отклоняются до сериализации и сохранения")
    void rejectsMissingFields() {
        // Подготовка набора обязательных полей.
        snapshot("Обязательные поля", List.of("entityType", "entityId", "newState", "changedByUserId"));
        // Действие.
        var errors = Allure.step("Записать снимки с отсутствующими полями", () -> List.of(
                assertThrows(BaseException.class, () -> service.recordChange(null, 42L, "state", 7L)),
                assertThrows(BaseException.class, () -> service.recordChange(EntityType.INCIDENT, null, "state", 7L)),
                assertThrows(BaseException.class, () -> service.recordChange(EntityType.INCIDENT, 42L, null, 7L)),
                assertThrows(BaseException.class, () -> service.recordChange(EntityType.INCIDENT, 42L, "state", null))));
        // Проверка отказов и отсутствия записи.
        equal("Сравнить коды отказов с ожидаемым результатом", List.of(400, 400, 400, 400), errors.stream().map(BaseException::getCode).toList());
        verifyNoInteractions(repository, mapper, time);
    }
}
