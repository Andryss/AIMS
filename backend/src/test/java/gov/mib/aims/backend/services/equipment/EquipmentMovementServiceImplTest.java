package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.*;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.*;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyEquipmentMovementCreatedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyEquipmentMovementCreatedProcessor;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.EquipmentMovementMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.incident;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMovementServiceImpl")
class EquipmentMovementServiceImplTest extends BaseFunctionalTest {
    @Mock private EquipmentMovementRepository movementRepository;
    @Mock private EquipmentMovementItemRepository itemRepository;
    @Mock private EquipmentMovementItems items;
    @Mock private IncidentRepository incidentRepository;
    @Mock private CurrentUserService currentUserService;
    @Mock private HistoryReader historyReader;
    @Mock private EntityHistoryService historyService;
    @Mock private EquipmentMovementResponseAssembler responseAssembler;
    @Mock private EquipmentMovementMapper mapper;
    @Mock private EquipmentMovementWorkflow workflow;
    @Mock private DbQueueService dbQueueService;
    @InjectMocks private EquipmentMovementServiceImpl service;

    @Test
    @DisplayName("Создание выдачи сохраняет тип, количество, автора и нормализованный комментарий")
    void createsIssue() {
        // Подготовка данных.
        var request = issueRequest();
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(movementRepository.saveAndFlush(any())).thenAnswer(call -> {
            EquipmentMovementEntity value = call.getArgument(0); value.setId(8L); return value;
        });
        var mapped = new EquipmentMovementResponse().id(8L);
        when(responseAssembler.toResponse(any())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Создать заявку на выдачу двух нейралайзеров", () -> service.create(request));
        // Проверка сохранённой заявки и аудита.
        ArgumentCaptor<EquipmentMovementEntity> saved = ArgumentCaptor.forClass(EquipmentMovementEntity.class);
        Allure.step("Получить сохранённую заявку", () -> verify(movementRepository).saveAndFlush(saved.capture()));
        var entity = saved.getValue(); snapshot("Сохранённая заявка", entity);
        equal("Проверить операцию выдачи", EquipmentMovementOperation.ISSUE, entity.getOperation());
        equal("Проверить исходный статус", EquipmentMovementStatus.PENDING, entity.getStatus());
        equal("Проверить основание заявки", 42L, entity.getIncidentId());
        equal("Проверить автора", 5L, entity.getCreatedByUserId());
        equal("Проверить тип оборудования", EquipmentType.NEURALYZER, entity.getEquipmentType());
        equal("Проверить количество", 2, entity.getQuantity());
        equal("Проверить комментарий без пробелов", "Для выезда", entity.getComment());
        equal("Проверить ответ", mapped, result);
        assertHistory(mapped, null);
        assertCreationNotification(8L);
        Allure.step("Проверить отсутствие выбора экземпляров до выполнения", () -> verifyNoInteractions(items));
    }

    @Test
    @DisplayName("Создание возврата берёт тип и держателя из выполненной выдачи")
    void createsReturnFromCompletedIssue() {
        // Подготовка данных.
        var source = movement(); source.setStatus(EquipmentMovementStatus.COMPLETED); source.setResponsibleUserId(7L);
        var equipment = new EquipmentEntity(); equipment.setId(11L); equipment.setStatus(EquipmentStatus.ISSUED);
        equipment.setHolderUserId(7L); equipment.setCurrentIssueMovementId(8L);
        var request = returnRequest();
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        when(movementRepository.findById(8L)).thenReturn(Optional.of(source));
        when(movementRepository.saveAndFlush(any())).thenAnswer(call -> {
            EquipmentMovementEntity value = call.getArgument(0); value.setId(9L); return value;
        });
        // Выполнение действия.
        Allure.step("Создать возврат экземпляра 11 из выдачи 8", () -> service.create(request));
        // Проверка сохранённых параметров и состава.
        ArgumentCaptor<EquipmentMovementEntity> saved = ArgumentCaptor.forClass(EquipmentMovementEntity.class);
        Allure.step("Проверить сохранение заявки и состава возврата", () -> {
            verify(movementRepository).saveAndFlush(saved.capture()); verify(items).save(9L, List.of(11L));
        });
        var entity = saved.getValue(); snapshot("Созданный возврат", entity);
        equal("Проверить тип из исходной выдачи", EquipmentType.NEURALYZER, entity.getEquipmentType());
        equal("Проверить количество выбранных экземпляров", 1, entity.getQuantity());
        equal("Проверить держателя из исходной выдачи", 7L, entity.getResponsibleUserId());
        equal("Проверить исходную выдачу", 8L, entity.getSourceIssueMovementId());
        assertCreationNotification(9L);
    }

    @Test
    @DisplayName("Автор изменяет тип, количество и комментарий ожидающей выдачи")
    void updatesOwnPendingIssue() {
        // Подготовка данных.
        var entity = movement(); mutable(entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        var request = issueRequest().equipmentType(EquipmentTypeApi.NEUTRALIZER).quantity(3);
        // Выполнение действия.
        Allure.step("Изменить ожидающую выдачу на три нейтрализатора", () -> service.update(8L, request));
        // Проверка состояния управляемой сущности.
        snapshot("Изменённая заявка", entity);
        equal("Проверить новый тип", EquipmentType.NEUTRALIZER, entity.getEquipmentType());
        equal("Проверить новое количество", 3, entity.getQuantity());
        equal("Проверить сохранение автора", 5L, entity.getCreatedByUserId());
        Allure.step("Проверить отсутствие преждевременного движения экземпляров", () -> verifyNoInteractions(items, itemRepository));
        Allure.step("Проверить отсутствие повторного уведомления о создании", () -> verifyNoInteractions(dbQueueService));
    }

    @Test
    @DisplayName("Кладовщик изменяет состав обрабатываемого возврата с заменой прежних позиций")
    void updatesProcessingReturn() {
        // Подготовка данных.
        var entity = movement(); entity.setOperation(EquipmentMovementOperation.RETURN);
        entity.setStatus(EquipmentMovementStatus.PROCESSING); entity.setSourceIssueMovementId(4L); mutable(entity);
        var source = movement(); source.setId(4L); source.setStatus(EquipmentMovementStatus.COMPLETED); source.setResponsibleUserId(7L);
        var equipment = new EquipmentEntity(); equipment.setId(11L); equipment.setStatus(EquipmentStatus.ISSUED);
        equipment.setHolderUserId(7L); equipment.setCurrentIssueMovementId(4L);
        when(currentUserService.hasAnyRole(Role.STOREKEEPER, Role.ADMIN)).thenReturn(true);
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        when(movementRepository.findById(4L)).thenReturn(Optional.of(source));
        // Выполнение действия.
        Allure.step("Заменить состав обрабатываемого возврата", () -> service.update(8L, returnRequest().sourceIssueMovementId(4L)));
        // Проверка состояния и замены состава.
        equal("Проверить количество выбранных экземпляров", 1, entity.getQuantity());
        equal("Проверить получателя исходной выдачи", 7L, entity.getResponsibleUserId());
        equal("Проверить сохранение статуса обработки", EquipmentMovementStatus.PROCESSING, entity.getStatus());
        Allure.step("Проверить удаление старых позиций перед сохранением новых", () -> {
            var order = inOrder(itemRepository, items);
            order.verify(items).lock(List.of(11L)); order.verify(itemRepository).deleteByMovementId(8L);
            order.verify(items).save(8L, List.of(11L));
        });
    }

    @Test
    @DisplayName("Автор без складских полномочий не может редактировать обрабатываемую заявку")
    void rejectsAuthorEditingProcessingMovement() {
        // Подготовка данных.
        var entity = movement(); entity.setStatus(EquipmentMovementStatus.PROCESSING); mutable(entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        var before = snapshot("Исходная заявка", entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить заявку после начала обработки", () -> assertThrows(
                BaseException.class, () -> service.update(8L, issueRequest().quantity(3))));
        // Проверка отказа.
        equal("Проверить запрет доступа", "auth.access_denied", error.getMessage());
        equal("Проверить неизменность заявки", before, snapshot("Заявка после отказа", entity));
        Allure.step("Проверить отсутствие складских действий и истории", () ->
                verifyNoInteractions(items, itemRepository, historyService, responseAssembler));
    }

    @Test
    @DisplayName("Изменение статуса передаёт нормализованную причину в workflow и аудит")
    void changesStatusThroughWorkflow() {
        // Подготовка данных.
        var entity = movement(); mutable(entity);
        var request = new ChangeEquipmentMovementStatusRequest().status(EquipmentMovementStatusApi.CANCELLED)
                .comment("  Потребность отпала  ");
        var mapped = new EquipmentMovementResponse().id(8L);
        when(responseAssembler.toResponse(entity)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Отменить заявку с причиной", () -> service.changeStatus(8L, request));
        // Проверка передачи параметров и аудита.
        equal("Проверить ответ", mapped, result);
        Allure.step("Проверить вызов перехода", () -> verify(workflow).changeStatus(entity,
                EquipmentMovementStatus.CANCELLED, "Потребность отпала", request.getRecipientUserId(), request.getEquipmentIds()));
        assertHistory(mapped, "Потребность отпала");
    }

    @Test
    @DisplayName("Завершённый инцидент запрещает создание заявки до складских операций")
    void rejectsClosedIncident() {
        // Подготовка данных.
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTION_COMPLETED)));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться создать заявку для завершённого инцидента", () ->
                assertThrows(BaseException.class, () -> service.create(issueRequest())));
        // Проверка отказа.
        equal("Проверить конфликт закрытого инцидента", "equipment.conflict", error.getMessage());
        Allure.step("Проверить отсутствие складских действий", () ->
                verifyNoInteractions(movementRepository, items, itemRepository, historyService, responseAssembler, dbQueueService));
    }

    @Test
    @DisplayName("Смена инцидента отклоняется без изменения исходной заявки")
    void rejectsChangingIncident() {
        // Подготовка данных.
        var entity = movement(); mutable(entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        var before = snapshot("Исходная заявка", entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться перенести заявку на другой инцидент", () ->
                assertThrows(BaseException.class, () -> service.update(8L, issueRequest().incidentId(99L))));
        // Проверка отказа и состояния.
        equal("Проверить запрет смены основания", "validation.error", error.getMessage());
        equal("Проверить сохранение исходной заявки", before, snapshot("Заявка после отказа", entity));
        Allure.step("Проверить отсутствие сохранений и истории", () -> {
            verify(movementRepository, never()).saveAndFlush(any()); verifyNoInteractions(items, itemRepository, historyService);
        });
    }

    @Test
    @DisplayName("Возврат чужого экземпляра отклоняется без сохранения состава")
    void rejectsEquipmentOutsideSourceIssue() {
        // Подготовка данных.
        var source = movement(); source.setStatus(EquipmentMovementStatus.COMPLETED); source.setResponsibleUserId(7L);
        var equipment = new EquipmentEntity(); equipment.setStatus(EquipmentStatus.ISSUED);
        equipment.setHolderUserId(99L); equipment.setCurrentIssueMovementId(8L);
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(items.lock(List.of(11L))).thenReturn(List.of(equipment));
        when(movementRepository.findById(8L)).thenReturn(Optional.of(source));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться вернуть экземпляр другого держателя", () ->
                assertThrows(BaseException.class, () -> service.create(returnRequest())));
        // Проверка отказа.
        equal("Проверить конфликт принадлежности", "equipment.conflict", error.getMessage());
        Allure.step("Проверить отсутствие сохранения и истории", () -> {
            verify(movementRepository, never()).saveAndFlush(any()); verify(items, never()).save(any(), any());
            verifyNoInteractions(historyService, responseAssembler);
        });
    }

    @Test
    @DisplayName("Список, карточка и история используют фильтры и идентификатор заявки")
    void readsMovementViews() {
        // Подготовка данных.
        var entity = movement();
        Page<EquipmentMovementEntity> page = new PageImpl<>(List.of(entity));
        var card = new EquipmentMovementResponse().id(8L);
        var list = new EquipmentMovementListResponse().items(List.of(card));
        Page<HistoryRecord<EquipmentMovementHistorySnapshot>> historyPage = Page.empty();
        var history = new EquipmentMovementHistoryListResponse().totalElements(0L);
        when(movementRepository.search(42L, 7L, "PENDING", "ISSUE", 11L, PageRequest.of(0, 10))).thenReturn(page);
        when(responseAssembler.toResponses(page.getContent())).thenReturn(List.of(card));
        when(mapper.toListResponse(page, List.of(card))).thenReturn(list);
        when(movementRepository.findById(8L)).thenReturn(Optional.of(entity));
        when(responseAssembler.toResponse(entity)).thenReturn(card);
        when(movementRepository.existsById(8L)).thenReturn(true);
        when(historyReader.read(EntityType.EQUIPMENT_MOVEMENT, 8L, 0, 10, EquipmentMovementHistorySnapshot.class)).thenReturn(historyPage);
        when(mapper.toHistoryListResponse(historyPage)).thenReturn(history);
        // Выполнение действий.
        var listed = Allure.step("Найти ожидающие выдачи", () -> service.list(42L, 7L,
                EquipmentMovementStatusApi.PENDING, EquipmentMovementOperationApi.ISSUE, 11L, 0, 10));
        var found = Allure.step("Открыть заявку 8", () -> service.getById(8L));
        var events = Allure.step("Открыть историю заявки 8", () -> service.listHistory(8L, 0, 10));
        // Проверка результатов и критериев чтения.
        equal("Проверить список", list, listed); equal("Проверить карточку", card, found); equal("Проверить историю", history, events);
        Allure.step("Проверить фильтры и адрес истории", () -> {
            verify(movementRepository).search(42L, 7L, "PENDING", "ISSUE", 11L, PageRequest.of(0, 10));
            verify(historyReader).read(EntityType.EQUIPMENT_MOVEMENT, 8L, 0, 10, EquipmentMovementHistorySnapshot.class);
        });
    }

    @Test
    @DisplayName("История отсутствующей заявки не читается")
    void rejectsMissingMovementHistory() {
        // Подготовка данных: заявка отсутствует.
        when(movementRepository.existsById(8L)).thenReturn(false);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться прочитать историю отсутствующей заявки", () ->
                assertThrows(BaseException.class, () -> service.listHistory(8L, 0, 10)));
        // Проверка отказа.
        equal("Проверить отсутствие заявки", "equipment_movement.not_found", error.getMessage());
        Allure.step("Проверить отсутствие чтения истории", () -> verifyNoInteractions(historyReader, mapper));
    }

    private void assertCreationNotification(long movementId) {
        ArgumentCaptor<NotifyEquipmentMovementCreatedPayload> payload =
                ArgumentCaptor.forClass(NotifyEquipmentMovementCreatedPayload.class);
        Allure.step("Проверить постановку уведомления о новой заявке", () -> verify(dbQueueService)
                .produceTask(eq(NotifyEquipmentMovementCreatedProcessor.class), payload.capture()));
        equal("Проверить идентификатор заявки в уведомлении", movementId, payload.getValue().getEquipmentMovementId());
    }

    private void assertHistory(EquipmentMovementResponse response, String comment) {
        ArgumentCaptor<EquipmentMovementHistorySnapshot> history = ArgumentCaptor.forClass(EquipmentMovementHistorySnapshot.class);
        Allure.step("Проверить снимок истории заявки", () -> verify(historyService)
                .recordChange(eq(EntityType.EQUIPMENT_MOVEMENT), eq(8L), history.capture()));
        equal("Проверить заявку в аудите", response, history.getValue().getMovement());
        equal("Проверить причину перехода в аудите", comment, history.getValue().getTransitionComment());
    }

    private void mutable(EquipmentMovementEntity entity) {
        when(movementRepository.findIncidentIdById(8L)).thenReturn(Optional.of(42L));
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(movementRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
    }

    private EquipmentMovementEntity movement() {
        var value = new EquipmentMovementEntity(); value.setId(8L); value.setIncidentId(42L);
        value.setOperation(EquipmentMovementOperation.ISSUE); value.setStatus(EquipmentMovementStatus.PENDING);
        value.setCreatedByUserId(5L); value.setEquipmentType(EquipmentType.NEURALYZER); value.setQuantity(2); return value;
    }

    private SaveEquipmentMovementRequest issueRequest() {
        return new SaveEquipmentMovementRequest().incidentId(42L).operation(EquipmentMovementOperationApi.ISSUE)
                .equipmentType(EquipmentTypeApi.NEURALYZER).quantity(2).comment("  Для выезда  ");
    }

    private SaveEquipmentMovementRequest returnRequest() {
        return new SaveEquipmentMovementRequest().incidentId(42L).operation(EquipmentMovementOperationApi.RETURN)
                .sourceIssueMovementId(8L).equipmentIds(List.of(11L));
    }
}
