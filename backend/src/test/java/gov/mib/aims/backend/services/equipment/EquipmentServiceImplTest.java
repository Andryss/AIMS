package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.EquipmentMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentServiceImpl")
class EquipmentServiceImplTest extends BaseFunctionalTest {
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private HistoryReader historyReader;
    @Mock private EquipmentRegistrationService registrationService;
    @Mock private EquipmentMapper mapper;
    @InjectMocks private EquipmentServiceImpl service;

    @Test
    @DisplayName("Поиск нормализует строку и передаёт фильтры и страницу")
    void searchesWithNormalizedFilters() {
        // Подготовка данных.
        Page<EquipmentEntity> page = new PageImpl<>(List.of(new EquipmentEntity()));
        when(equipmentRepository.search("модель", "NEURALYZER", "ISSUED", 7L, PageRequest.of(1, 5))).thenReturn(page);
        EquipmentListResponse mapped = new EquipmentListResponse().totalElements(1L);
        when(mapper.toListResponse(page)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Найти выданные нейралайзеры держателя 7", () -> service.list(
                "  МоДеЛь  ", EquipmentTypeApi.NEURALYZER, EquipmentStatusApi.ISSUED, 7L, 1, 5));
        // Проверка результата и критериев поиска.
        equal("Проверить страницу ответа", mapped, result);
        Allure.step("Проверить нормализованный поиск", () -> verify(equipmentRepository)
                .search("модель", "NEURALYZER", "ISSUED", 7L, PageRequest.of(1, 5)));
    }

    @Test
    @DisplayName("Создание и исправление реквизитов используют регистрацию с правильными параметрами")
    void delegatesRegistrationAndUpdate() {
        // Подготовка данных.
        SaveEquipmentRequest request = new SaveEquipmentRequest().type(EquipmentTypeApi.NEURALYZER)
                .model("Модель").serialNumber("SN-1");
        EquipmentResponse created = new EquipmentResponse().id(1L);
        EquipmentResponse updated = new EquipmentResponse().id(2L);
        when(registrationService.register(EquipmentType.NEURALYZER, "Модель", "SN-1", null,
                EquipmentHistoryEventApi.REGISTERED)).thenReturn(created);
        when(registrationService.update(2L, EquipmentType.NEURALYZER, "Модель", "SN-1")).thenReturn(updated);
        snapshot("Реквизиты запроса", request);
        // Выполнение действий.
        var createResult = Allure.step("Создать складской экземпляр", () -> service.create(request));
        var updateResult = Allure.step("Изменить реквизиты экземпляра 2", () -> service.update(2L, request));
        // Проверка результатов и переданных параметров.
        equal("Проверить ответ создания", created, createResult);
        equal("Проверить ответ изменения", updated, updateResult);
        Allure.step("Проверить регистрацию и изменение реквизитов", () -> {
            verify(registrationService).register(EquipmentType.NEURALYZER, "Модель", "SN-1", null,
                    EquipmentHistoryEventApi.REGISTERED);
            verify(registrationService).update(2L, EquipmentType.NEURALYZER, "Модель", "SN-1");
        });
    }

    @Test
    @DisplayName("Карточка и история читаются для существующего экземпляра")
    void readsCardAndHistory() {
        // Подготовка данных.
        EquipmentEntity entity = new EquipmentEntity(); entity.setId(1L);
        EquipmentResponse card = new EquipmentResponse().id(1L);
        Page<HistoryRecord<EquipmentHistorySnapshot>> events = Page.empty();
        EquipmentHistoryListResponse history = new EquipmentHistoryListResponse().totalElements(0L);
        when(equipmentRepository.findById(1L)).thenReturn(Optional.of(entity));
        when(mapper.toResponse(entity)).thenReturn(card);
        when(equipmentRepository.existsById(1L)).thenReturn(true);
        when(historyReader.read(EntityType.EQUIPMENT, 1L, 0, 10, EquipmentHistorySnapshot.class)).thenReturn(events);
        when(mapper.toHistoryListResponse(events)).thenReturn(history);
        // Выполнение действий.
        var response = Allure.step("Открыть карточку экземпляра 1", () -> service.getById(1L));
        var historyResponse = Allure.step("Открыть историю экземпляра 1", () -> service.listHistory(1L, 0, 10));
        // Проверка результатов и адреса истории.
        equal("Проверить карточку", card, response);
        equal("Проверить историю", history, historyResponse);
        Allure.step("Проверить чтение истории оборудования", () -> verify(historyReader)
                .read(EntityType.EQUIPMENT, 1L, 0, 10, EquipmentHistorySnapshot.class));
    }

    @Test
    @DisplayName("Отсутствующий экземпляр не передаётся мапперу и читателю истории")
    void rejectsMissingEquipment() {
        // Подготовка данных: экземпляр отсутствует.
        when(equipmentRepository.findById(1L)).thenReturn(Optional.empty());
        // Выполнение действий.
        BaseException card = Allure.step("Попытаться открыть отсутствующую карточку", () ->
                assertThrows(BaseException.class, () -> service.getById(1L)));
        BaseException history = Allure.step("Попытаться открыть историю отсутствующего экземпляра", () ->
                assertThrows(BaseException.class, () -> service.listHistory(1L, 0, 10)));
        // Проверка отказов.
        equal("Проверить отсутствие карточки", "equipment.not_found", card.getMessage());
        equal("Проверить отсутствие истории", "equipment.not_found", history.getMessage());
        Allure.step("Проверить отсутствие последующей обработки", () -> verifyNoInteractions(mapper, historyReader, registrationService));
    }
}
