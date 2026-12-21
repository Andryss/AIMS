package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.EquipmentMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentRegistrationService")
class EquipmentRegistrationServiceTest extends BaseFunctionalTest {
    @Mock private EquipmentRepository repository;
    @Mock private EquipmentMapper mapper;
    @Mock private EntityHistoryService historyService;
    @InjectMocks private EquipmentRegistrationService service;

    @Test
    @DisplayName("Регистрация нормализует реквизиты и записывает происхождение и историю")
    void registersAvailableEquipment() {
        // Подготовка данных.
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            EquipmentEntity entity = call.getArgument(0); entity.setId(10L); return entity;
        });
        EquipmentResponse mapped = new EquipmentResponse().id(10L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Зарегистрировать поставленный нейралайзер", () -> service.register(
                EquipmentType.NEURALYZER, "  Модель А  ", "  SN-10  ", 6L, EquipmentHistoryEventApi.RECEIVED));
        // Проверка сохранённого состояния.
        ArgumentCaptor<EquipmentEntity> captor = ArgumentCaptor.forClass(EquipmentEntity.class);
        ArgumentCaptor<EquipmentHistorySnapshot> history = ArgumentCaptor.forClass(EquipmentHistorySnapshot.class);
        Allure.step("Проверить сохранение оборудования и аудита", () -> {
            verify(repository).saveAndFlush(captor.capture());
            verify(historyService).recordChange(eq(EntityType.EQUIPMENT), eq(10L), history.capture());
        });
        EquipmentEntity saved = captor.getValue();
        snapshot("Сохранённый экземпляр", saved);
        equal("Проверить модель без пробелов", "Модель А", saved.getModel());
        equal("Проверить серийный номер без пробелов", "SN-10", saved.getSerialNumber());
        equal("Проверить исходный статус", EquipmentStatus.AVAILABLE, saved.getStatus());
        equal("Проверить тип оборудования", EquipmentType.NEURALYZER, saved.getType());
        equal("Проверить тендер происхождения", 6L, saved.getSourceTenderId());
        equal("Проверить отсутствие держателя", null, saved.getHolderUserId());
        equal("Проверить событие аудита", EquipmentHistoryEventApi.RECEIVED, history.getValue().getEvent());
        equal("Проверить оборудование в аудите", mapped, history.getValue().getEquipment());
        equal("Проверить ответ регистрации", mapped, result);
    }

    @Test
    @DisplayName("Изменение реквизитов сохраняет выдачу и происхождение экземпляра")
    void updatesDetailsWithoutReplacingOwnership() {
        // Подготовка данных.
        EquipmentEntity entity = new EquipmentEntity(); entity.setId(10L); entity.setStatus(EquipmentStatus.ISSUED);
        entity.setHolderUserId(7L); entity.setCurrentIssueMovementId(8L); entity.setSourceTenderId(6L);
        var before = snapshot("Исходный экземпляр", entity);
        when(repository.updateDetails(10L, "NEUTRALIZER", "Новое имя", "SN-11")).thenReturn(1);
        when(repository.findById(10L)).thenReturn(Optional.of(entity));
        EquipmentResponse mapped = new EquipmentResponse().id(10L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Изменить реквизиты выданного экземпляра", () ->
                service.update(10L, EquipmentType.NEUTRALIZER, " Новое имя ", " SN-11 "));
        // Проверка результата и способа сохранения.
        equal("Проверить ответ изменения", mapped, result);
        equal("Проверить сохранение актуального состояния экземпляра", before, snapshot("Экземпляр после изменения", entity));
        ArgumentCaptor<EquipmentHistorySnapshot> history = ArgumentCaptor.forClass(EquipmentHistorySnapshot.class);
        Allure.step("Проверить обновление только реквизитов и запись события", () -> {
            verify(repository).updateDetails(10L, "NEUTRALIZER", "Новое имя", "SN-11");
            verify(repository, never()).saveAndFlush(any());
            verify(historyService).recordChange(eq(EntityType.EQUIPMENT), eq(10L), history.capture());
        });
        equal("Проверить тип события обновления", EquipmentHistoryEventApi.UPDATED, history.getValue().getEvent());
    }

    @Test
    @DisplayName("Занятый серийный номер преобразуется в конфликт без записи истории")
    void rejectsDuplicateSerial() {
        // Подготовка данных.
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate serial"));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться зарегистрировать занятый номер", () -> assertThrows(
                BaseException.class, () -> service.register(EquipmentType.NEURALYZER, "А", "SN", null,
                        EquipmentHistoryEventApi.REGISTERED)));
        // Проверка отказа.
        equal("Проверить код конфликта", 409, error.getCode());
        equal("Проверить причину конфликта", "equipment.conflict", error.getMessage());
        Allure.step("Проверить отсутствие аудита неуспешной регистрации", () -> verifyNoInteractions(mapper, historyService));
    }

    @Test
    @DisplayName("Обновление отсутствующего экземпляра не пишет историю")
    void rejectsMissingUpdate() {
        // Подготовка данных: обновлено ноль строк.
        when(repository.updateDetails(10L, "NEURALYZER", "А", "SN")).thenReturn(0);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить отсутствующий экземпляр", () -> assertThrows(
                BaseException.class, () -> service.update(10L, EquipmentType.NEURALYZER, "А", "SN")));
        // Проверка отказа.
        equal("Проверить причину отсутствия", "equipment.not_found", error.getMessage());
        Allure.step("Проверить отсутствие аудита", () -> verifyNoInteractions(mapper, historyService));
    }

    @Test
    @DisplayName("Пустые реквизиты отклоняются до записи в хранилище")
    void rejectsBlankDetails() {
        // Подготовка данных.
        snapshot("Модель в запросе", "  ");
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться зарегистрировать пустую модель", () -> assertThrows(
                BaseException.class, () -> service.register(EquipmentType.NEURALYZER, "  ", "SN", null,
                        EquipmentHistoryEventApi.REGISTERED)));
        // Проверка отказа.
        equal("Проверить ошибку реквизитов", "validation.error", error.getMessage());
        Allure.step("Проверить отсутствие побочных действий", () -> verifyNoInteractions(repository, mapper, historyService));
    }
}
