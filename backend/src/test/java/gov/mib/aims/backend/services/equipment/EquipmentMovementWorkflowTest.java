package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.*;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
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

import java.time.Instant;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMovementWorkflow")
class EquipmentMovementWorkflowTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private CurrentUserService currentUserService;
    @Mock private AppUserRepository userRepository;
    @Mock private EquipmentMovementItemRepository itemRepository;
    @Mock private EquipmentMovementItems items;
    @Mock private EntityHistoryService historyService;
    @Mock private EquipmentMapper equipmentMapper;
    @Mock private ChronoService chronoService;
    @InjectMocks private EquipmentMovementWorkflow workflow;

    @Test
    @DisplayName("Выполнение выдачи назначает держателя каждому экземпляру и пишет историю")
    void completesIssue() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE);
        var equipment = equipment(11L, EquipmentStatus.AVAILABLE);
        allowStorekeeper();
        when(userRepository.existsById(7L)).thenReturn(true);
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        when(chronoService.now()).thenReturn(NOW);
        EquipmentResponse mapped = new EquipmentResponse().id(11L);
        when(equipmentMapper.toResponse(equipment)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Выполнить выдачу нейралайзера сотруднику 7", () -> workflow.changeStatus(
                movement, EquipmentMovementStatus.COMPLETED, null, 7L, List.of(11L)));
        // Проверка изменённого состояния и аудита.
        snapshot("Выданное оборудование", equipment);
        equal("Проверить изменённую заявку", movement, result);
        equal("Проверить завершение заявки", EquipmentMovementStatus.COMPLETED, movement.getStatus());
        equal("Проверить время завершения", NOW, movement.getCompletedAt());
        equal("Проверить статус экземпляра", EquipmentStatus.ISSUED, equipment.getStatus());
        equal("Проверить держателя экземпляра", 7L, equipment.getHolderUserId());
        equal("Проверить связь с выдачей", 8L, equipment.getCurrentIssueMovementId());
        equal("Проверить получателя заявки", 7L, movement.getResponsibleUserId());
        ArgumentCaptor<EquipmentHistorySnapshot> history = ArgumentCaptor.forClass(EquipmentHistorySnapshot.class);
        Allure.step("Проверить сохранение состава и аудита выдачи", () -> {
            verify(items).save(8L, List.of(11L));
            verify(historyService).recordChange(eq(EntityType.EQUIPMENT), eq(11L), history.capture());
        });
        equal("Проверить событие выдачи", EquipmentHistoryEventApi.ISSUED, history.getValue().getEvent());
        equal("Проверить заявку в аудите", 8L, history.getValue().getMovementId());
        equal("Проверить снимок экземпляра", mapped, history.getValue().getEquipment());
    }

    @Test
    @DisplayName("Выполнение возврата освобождает экземпляр и снимает связь с выдачей")
    void completesReturn() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.RETURN);
        movement.setResponsibleUserId(7L); movement.setSourceIssueMovementId(4L);
        var equipment = equipment(11L, EquipmentStatus.ISSUED);
        equipment.setHolderUserId(7L); equipment.setCurrentIssueMovementId(4L);
        var item = new EquipmentMovementItemEntity(); item.setEquipmentItemId(11L);
        allowStorekeeper();
        when(itemRepository.findAllByMovementIdInOrderByIdAsc(List.of(8L))).thenReturn(List.of(item));
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Принять возврат ранее выданного экземпляра", () -> workflow.changeStatus(
                movement, EquipmentMovementStatus.COMPLETED, null, null, null));
        // Проверка состояния.
        snapshot("Возвращённый экземпляр", equipment);
        equal("Проверить доступность экземпляра", EquipmentStatus.AVAILABLE, equipment.getStatus());
        equal("Проверить снятие держателя", null, equipment.getHolderUserId());
        equal("Проверить снятие выдачи", null, equipment.getCurrentIssueMovementId());
        equal("Проверить завершение возврата", EquipmentMovementStatus.COMPLETED, movement.getStatus());
        ArgumentCaptor<EquipmentHistorySnapshot> history = ArgumentCaptor.forClass(EquipmentHistorySnapshot.class);
        Allure.step("Проверить аудит возврата без повторного сохранения состава", () -> {
            verify(historyService).recordChange(eq(EntityType.EQUIPMENT), eq(11L), history.capture());
            verify(items, never()).save(any(), any());
        });
        equal("Проверить событие возврата", EquipmentHistoryEventApi.RETURNED, history.getValue().getEvent());
    }

    @Test
    @DisplayName("Кладовщик берёт ожидающую заявку в обработку без передачи оборудования")
    void startsProcessing() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE); movement.setStatus(EquipmentMovementStatus.PENDING);
        allowStorekeeper();
        // Выполнение действия.
        Allure.step("Начать обработку заявки", () -> workflow.changeStatus(
                movement, EquipmentMovementStatus.PROCESSING, null, null, null));
        // Проверка результата.
        equal("Проверить статус обработки", EquipmentMovementStatus.PROCESSING, movement.getStatus());
        Allure.step("Проверить отсутствие передачи оборудования", () -> verifyNoInteractions(items, itemRepository, historyService));
    }

    @Test
    @DisplayName("Автор отменяет ожидающую заявку с обязательной причиной")
    void authorCancelsPendingMovement() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE); movement.setStatus(EquipmentMovementStatus.PENDING);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        // Выполнение действия.
        Allure.step("Отменить собственную заявку с причиной", () -> workflow.changeStatus(
                movement, EquipmentMovementStatus.CANCELLED, "Потребность отпала", null, List.of()));
        // Проверка результата.
        equal("Проверить статус отмены", EquipmentMovementStatus.CANCELLED, movement.getStatus());
        Allure.step("Проверить отсутствие складских действий", () -> verifyNoInteractions(items, itemRepository, historyService));
    }

    @Test
    @DisplayName("Отказ по занятому экземпляру не меняет ни один экземпляр набора")
    void rejectsUnavailableItemBeforeMutatingEquipment() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE); movement.setQuantity(2);
        var available = equipment(11L, EquipmentStatus.AVAILABLE);
        var occupied = equipment(12L, EquipmentStatus.ISSUED);
        var before = snapshot("Исходный набор", List.of(available, occupied));
        allowStorekeeper();
        when(userRepository.existsById(7L)).thenReturn(true);
        when(items.lock(List.of(11L, 12L))).thenReturn(List.of(available, occupied));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться выдать набор с занятым экземпляром", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(movement, EquipmentMovementStatus.COMPLETED,
                        null, 7L, List.of(11L, 12L))));
        // Проверка отказа и защиты от частичной выдачи.
        equal("Проверить конфликт доступности", "equipment.conflict", error.getMessage());
        equal("Проверить сохранение исходного набора", before, snapshot("Набор после отказа", List.of(available, occupied)));
        equal("Проверить незавершённый статус заявки", EquipmentMovementStatus.PROCESSING, movement.getStatus());
        Allure.step("Проверить отсутствие состава и аудита выдачи", () -> {
            verify(items, never()).save(any(), any()); verifyNoInteractions(historyService, equipmentMapper, chronoService);
        });
    }

    @Test
    @DisplayName("Отмена без причины отклоняется без изменения заявки")
    void rejectsCancellationWithoutReason() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE);
        var before = snapshot("Исходная заявка", movement);
        allowStorekeeper();
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться отменить заявку без причины", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(movement, EquipmentMovementStatus.CANCELLED, " ", null, null)));
        // Проверка отказа.
        equal("Проверить ошибку причины", "validation.error", error.getMessage());
        equal("Проверить неизменность заявки", before, snapshot("Заявка после отказа", movement));
        Allure.step("Проверить отсутствие передачи", () -> verifyNoInteractions(items, historyService, userRepository));
    }

    @Test
    @DisplayName("Выдача без получателя отклоняется до блокировки экземпляров")
    void rejectsMissingRecipient() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE); allowStorekeeper();
        var before = snapshot("Исходная заявка", movement);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться выдать экземпляр без получателя", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(movement, EquipmentMovementStatus.COMPLETED, null, null, List.of(11L))));
        // Проверка отказа.
        equal("Проверить ошибку получателя", "validation.error", error.getMessage());
        equal("Проверить неизменность заявки", before, snapshot("Заявка после отказа", movement));
        Allure.step("Проверить отсутствие складских действий", () -> verifyNoInteractions(items, userRepository, historyService));
    }

    @Test
    @DisplayName("Возврат экземпляра из другой выдачи отклоняется без снятия держателя")
    void rejectsStaleReturn() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.RETURN);
        movement.setResponsibleUserId(7L); movement.setSourceIssueMovementId(4L);
        var equipment = equipment(11L, EquipmentStatus.ISSUED);
        equipment.setHolderUserId(7L); equipment.setCurrentIssueMovementId(99L);
        var before = snapshot("Исходный экземпляр", equipment);
        var item = new EquipmentMovementItemEntity(); item.setEquipmentItemId(11L);
        allowStorekeeper();
        when(itemRepository.findAllByMovementIdInOrderByIdAsc(List.of(8L))).thenReturn(List.of(item));
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться завершить устаревший возврат", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(movement, EquipmentMovementStatus.COMPLETED, null, null, null)));
        // Проверка отказа и состояния экземпляра.
        equal("Проверить конфликт исходной выдачи", "equipment.conflict", error.getMessage());
        equal("Проверить сохранение держателя и выдачи", before, snapshot("Экземпляр после отказа", equipment));
        equal("Проверить незавершённый возврат", EquipmentMovementStatus.PROCESSING, movement.getStatus());
        Allure.step("Проверить отсутствие аудита и завершения", () -> verifyNoInteractions(historyService, chronoService));
    }

    @Test
    @DisplayName("Посторонний пользователь не может завершить выдачу")
    void rejectsUnauthorizedCompletion() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE);
        var before = snapshot("Исходная заявка", movement);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться завершить выдачу без полномочий", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(movement, EquipmentMovementStatus.COMPLETED, null, 7L, List.of(11L))));
        // Проверка отказа.
        equal("Проверить запрет доступа", "auth.access_denied", error.getMessage());
        equal("Проверить неизменность заявки", before, snapshot("Заявка после отказа", movement));
        Allure.step("Проверить отсутствие складских действий", () -> verifyNoInteractions(items, userRepository, historyService));
    }

    @Test
    @DisplayName("Завершённую заявку нельзя вернуть в обработку")
    void rejectsInvalidTransition() {
        // Подготовка данных.
        var movement = movement(EquipmentMovementOperation.ISSUE); movement.setStatus(EquipmentMovementStatus.COMPLETED);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться повторно обработать завершённую заявку", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(movement, EquipmentMovementStatus.PROCESSING, null, null, null)));
        // Проверка отказа.
        equal("Проверить недопустимый переход", "validation.error", error.getMessage());
        equal("Проверить сохранение завершённого статуса", EquipmentMovementStatus.COMPLETED, movement.getStatus());
        Allure.step("Проверить отсутствие обращений к зависимостям", () -> verifyNoInteractions(currentUserService, items, historyService));
    }

    private void allowStorekeeper() {
        when(currentUserService.hasAnyRole(Role.STOREKEEPER, Role.ADMIN)).thenReturn(true);
    }

    private EquipmentMovementEntity movement(EquipmentMovementOperation operation) {
        var entity = new EquipmentMovementEntity(); entity.setId(8L); entity.setOperation(operation);
        entity.setStatus(EquipmentMovementStatus.PROCESSING); entity.setCreatedByUserId(5L);
        entity.setEquipmentType(EquipmentType.NEURALYZER); entity.setQuantity(1); return entity;
    }

    private EquipmentEntity equipment(Long id, EquipmentStatus status) {
        var entity = new EquipmentEntity(); entity.setId(id); entity.setType(EquipmentType.NEURALYZER);
        entity.setStatus(status); return entity;
    }
}
