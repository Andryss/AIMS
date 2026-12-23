package gov.mib.aims.backend.services.tender;

import gov.mib.aims.backend.entity.*;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.*;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyTenderCreatedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyTenderCreatedProcessor;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.TenderMapper;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.incident;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderServiceImpl")
class TenderServiceImplTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private TenderRepository repository;
    @Mock private IncidentRepository incidentRepository;
    @Mock private EquipmentMovementRepository movementRepository;
    @Mock private HistoryReader historyReader;
    @Mock private TenderHistoryService historyService;
    @Mock private TenderParticipantRepository participantRepository;
    @Mock private CurrentUserService currentUserService;
    @Mock private TenderMapper mapper;
    @Mock private TenderWorkflow workflow;
    @Mock private ChronoService chronoService;
    @Mock private DbQueueService dbQueueService;
    @InjectMocks private TenderServiceImpl service;

    @Test
    @DisplayName("Создание потребности сохраняет условия, тип, автора и основание")
    void createsNeed() {
        // Подготовка данных.
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            TenderEntity entity = call.getArgument(0);
            entity.setId(8L);
            return entity;
        });
        when(incidentRepository.existsById(42L)).thenReturn(true);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(chronoService.now()).thenReturn(NOW);
        var mapped = new TenderResponse().id(8L);
        when(historyService.record(any(), isNull())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Создать потребность в двух нейралайзерах", () -> service.create(request()));
        // Проверка сохранённой сущности.
        var entity = savedTender(); snapshot("Созданная потребность", entity);
        equal("Проверить начальный статус", TenderStatus.NEED, entity.getStatus());
        equal("Проверить автора потребности", 5L, entity.getCreatedByUserId());
        equal("Проверить инцидент-основание", 42L, entity.getIncidentId());
        equal("Проверить тип оборудования", EquipmentType.NEURALYZER, entity.getEquipmentType());
        equal("Проверить количество", 2, entity.getQuantity());
        equal("Проверить нормализацию условий", "Доставка на склад", entity.getConditions());
        equal("Проверить дату создания потребности", NOW, entity.getUpdatedAt());
        equal("Проверить ответ", mapped, result);
        Allure.step("Проверить аудит нового тендера", () -> verify(historyService).record(entity, null));
        ArgumentCaptor<NotifyTenderCreatedPayload> payload = ArgumentCaptor.forClass(NotifyTenderCreatedPayload.class);
        Allure.step("Проверить постановку уведомления о новом тендере", () -> verify(dbQueueService)
                .produceTask(eq(NotifyTenderCreatedProcessor.class), payload.capture()));
        equal("Проверить идентификатор тендера в уведомлении", 8L, payload.getValue().getTenderId());
    }

    @Test
    @DisplayName("Тендер по обрабатываемой выдаче связывается с её заявкой")
    void createsNeedForProcessingIssue() {
        // Подготовка данных.
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            TenderEntity entity = call.getArgument(0);
            entity.setId(8L);
            return entity;
        });
        var movement = new EquipmentMovementEntity(); movement.setId(9L); movement.setIncidentId(42L);
        movement.setOperation(EquipmentMovementOperation.ISSUE); movement.setStatus(EquipmentMovementStatus.PROCESSING);
        movement.setEquipmentType(EquipmentType.NEURALYZER);
        when(currentUserService.hasPermission(Permission.EQUIPMENT_MOVEMENT_PROCESS)).thenReturn(true);
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(movementRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(movement));
        // Выполнение действия.
        Allure.step("Создать закупку по обрабатываемой выдаче 9", () -> service.create(request().equipmentMovementId(9L)));
        // Проверка связи и порядка блокировок.
        var entity = savedTender();
        equal("Проверить исходную заявку", 9L, entity.getEquipmentMovementId());
        equal("Проверить тип связанного тендера", EquipmentType.NEURALYZER, entity.getEquipmentType());
        Allure.step("Проверить блокировку инцидента перед заявкой", () -> {
            var order = inOrder(incidentRepository, movementRepository);
            order.verify(incidentRepository).findByIdForUpdate(42L);
            order.verify(movementRepository).findByIdForUpdate(9L);
        });
    }

    @Test
    @DisplayName("Несовпадающий тип исходной выдачи запрещает создание связанной закупки")
    void rejectsMismatchedSourceMovement() {
        // Подготовка данных.
        var movement = new EquipmentMovementEntity(); movement.setId(9L); movement.setIncidentId(42L);
        movement.setOperation(EquipmentMovementOperation.ISSUE); movement.setStatus(EquipmentMovementStatus.PROCESSING);
        movement.setEquipmentType(EquipmentType.NEUTRALIZER);
        when(currentUserService.hasPermission(Permission.EQUIPMENT_MOVEMENT_PROCESS)).thenReturn(true);
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(movementRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(movement));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться закупить нейралайзеры по заявке на нейтрализаторы", () -> assertThrows(
                BaseException.class, () -> service.create(request().equipmentMovementId(9L))));
        // Проверка отказа.
        assertRejected(error, "validation.error");
        equal("Проверить сохранение типа исходной заявки", EquipmentType.NEUTRALIZER, movement.getEquipmentType());
    }

    @Test
    @DisplayName("Автор потребности изменяет количество до поступления предложений")
    void updatesOwnNeed() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); mutable(entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Увеличить потребность до трёх экземпляров", () -> service.update(8L, request().quantity(3)));
        // Проверка изменённого состояния.
        equal("Проверить изменённое количество", 3, entity.getQuantity());
        equal("Проверить сохранение автора", 5L, entity.getCreatedByUserId());
        equal("Проверить нормализованные условия", "Доставка на склад", entity.getConditions());
        equal("Проверить дату обновления", NOW, entity.getUpdatedAt());
        Allure.step("Проверить сохранение и аудит изменённой потребности", () -> {
            verify(repository).saveAndFlush(entity); verify(historyService).record(entity, null);
        });
        Allure.step("Проверить отсутствие повторного уведомления о создании", () -> verifyNoInteractions(dbQueueService));
    }

    @Test
    @DisplayName("Полученные предложения запрещают изменение количества закупки")
    void rejectsQuantityChangeAfterOffers() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); mutable(entity); var before = snapshot("Исходный тендер", entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(participantRepository.existsByTenderId(8L)).thenReturn(true);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться увеличить количество после получения предложений", () -> assertThrows(
                BaseException.class, () -> service.update(8L, request().quantity(3))));
        // Проверка отказа.
        assertRejected(error, "tender.conflict");
        equal("Проверить неизменность тендера", before, snapshot("Тендер после отказа", entity));
    }

    @Test
    @DisplayName("Посторонний пользователь не может редактировать потребность")
    void rejectsUnauthorizedUpdate() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); mutable(entity); var before = snapshot("Исходный тендер", entity);
        when(currentUserService.getCurrentUserId()).thenReturn(7L);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить чужую потребность без полномочий", () -> assertThrows(
                BaseException.class, () -> service.update(8L, request())));
        // Проверка отказа.
        assertRejected(error, "auth.access_denied");
        equal("Проверить неизменность тендера", before, snapshot("Тендер после отказа", entity));
    }

    @Test
    @DisplayName("Тендер в ожидании поставки нельзя редактировать")
    void rejectsUpdateAfterWinnerSelection() {
        // Подготовка данных.
        var entity = tender(TenderStatus.AWAITING_DELIVERY); mutable(entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить тендер после выбора победителя", () -> assertThrows(
                BaseException.class, () -> service.update(8L, request())));
        // Проверка отказа.
        assertRejected(error, "tender.conflict");
        equal("Проверить сохранение количества", 2, entity.getQuantity());
        Allure.step("Проверить отсутствие проверки участников", () -> verifyNoInteractions(participantRepository));
    }

    @Test
    @DisplayName("Смена типа оборудования связанного тендера отклоняется")
    void rejectsChangingLinkedEquipmentType() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); entity.setEquipmentMovementId(9L); mutable(entity);
        var before = snapshot("Исходный тендер", entity);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить тип связанной закупки", () -> assertThrows(
                BaseException.class, () -> service.update(8L,
                        request().equipmentMovementId(9L).equipmentType(EquipmentTypeApi.NEUTRALIZER))));
        // Проверка отказа.
        assertRejected(error, "validation.error");
        equal("Проверить неизменность связанного тендера", before, snapshot("Тендер после отказа", entity));
    }

    @Test
    @DisplayName("Выбор победителя меняет только участника указанного тендера и сохраняет историю")
    void selectsWinner() {
        // Подготовка данных.
        var entity = tender(TenderStatus.COLLECTING_OFFERS); entity.setUpdatedAt(NOW); mutable(entity);
        var participant = new TenderParticipantEntity(); participant.setId(3L); participant.setTenderId(8L);
        participant.setStatus(TenderParticipantStatus.PARTICIPATING);
        when(participantRepository.findByIdAndTenderId(3L, 8L)).thenReturn(Optional.of(participant));
        var mapped = new TenderResponse().id(8L).winnerParticipantId(3L);
        when(historyService.record(entity, null)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Выбрать участника 3 победителем тендера 8", () -> service.selectWinner(
                8L, new SelectTenderWinnerRequest().participantId(3L)));
        // Проверка участника и сохранённых аргументов.
        snapshot("Выбранный участник", participant);
        equal("Проверить статус победителя", TenderParticipantStatus.WINNER, participant.getStatus());
        equal("Проверить дату участника из тендера", NOW, participant.getUpdatedAt());
        equal("Проверить ответ выбора", mapped, result);
        Allure.step("Проверить workflow, сохранение победителя и историю", () -> {
            verify(workflow).selectWinner(entity); verify(participantRepository).save(participant);
            verify(repository).saveAndFlush(entity); verify(historyService).record(entity, null);
        });
    }

    @Test
    @DisplayName("Участник другого тендера не может стать победителем текущего")
    void rejectsForeignWinner() {
        // Подготовка данных.
        mutable(tender(TenderStatus.COLLECTING_OFFERS));
        when(participantRepository.findByIdAndTenderId(3L, 8L)).thenReturn(Optional.empty());
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться выбрать участника вне текущего тендера", () -> assertThrows(
                BaseException.class, () -> service.selectWinner(8L, new SelectTenderWinnerRequest().participantId(3L))));
        // Проверка отказа.
        assertRejected(error, "tender_participant.not_found");
        Allure.step("Проверить отсутствие выбора и сохранения участника", () -> {
            verifyNoInteractions(workflow); verify(participantRepository, never()).save(any());
        });
    }

    @Test
    @DisplayName("Изменение статуса передаёт причину в workflow и аудит")
    void delegatesStatusChange() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); mutable(entity);
        var mapped = new TenderResponse().id(8L);
        when(historyService.record(entity, "Причина отмены")).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Отменить тендер с причиной", () -> service.changeStatus(8L,
                new ChangeTenderStatusRequest().status(TenderStatusApi.CANCELLED).comment("Причина отмены")));
        // Проверка параметров, сохранения и ответа.
        equal("Проверить ответ отмены", mapped, result);
        Allure.step("Проверить переход и аудит", () -> {
            verify(workflow).changeStatus(entity, TenderStatus.CANCELLED, "Причина отмены");
            verify(repository).saveAndFlush(entity); verify(historyService).record(entity, "Причина отмены");
        });
    }

    @Test
    @DisplayName("Поиск и карточка подставляют победителя без отдельных запросов для каждого тендера")
    void readsViewsWithWinners() {
        // Подготовка данных.
        var entity = tender(TenderStatus.AWAITING_DELIVERY);
        var winner = new TenderParticipantEntity(); winner.setId(3L); winner.setTenderId(8L);
        Page<TenderEntity> page = new PageImpl<>(List.of(entity));
        var card = new TenderResponse().id(8L).winnerParticipantId(3L);
        var list = new TenderListResponse().items(List.of(card));
        when(repository.search("доставка", "AWAITING_DELIVERY", "NEURALYZER", 42L, 9L, PageRequest.of(0, 10))).thenReturn(page);
        when(participantRepository.findByTenderIdInAndStatus(List.of(8L), TenderParticipantStatus.WINNER)).thenReturn(List.of(winner));
        when(mapper.toListResponse(page, Map.of(8L, 3L))).thenReturn(list);
        when(repository.findById(8L)).thenReturn(Optional.of(entity));
        when(mapper.toResponse(entity, 3L)).thenReturn(card);
        Page<HistoryRecord<TenderHistorySnapshot>> historyPage = Page.empty();
        var history = new TenderHistoryListResponse().totalElements(0L);
        when(historyReader.read(EntityType.TENDER, 8L, 0, 10, TenderHistorySnapshot.class)).thenReturn(historyPage);
        when(mapper.toHistoryListResponse(historyPage)).thenReturn(history);
        // Выполнение действий.
        var listed = Allure.step("Найти тендеры в ожидании поставки", () -> service.list(" ДОСТАВКА ",
                TenderStatusApi.AWAITING_DELIVERY, EquipmentTypeApi.NEURALYZER, 42L, 9L, 0, 10));
        var found = Allure.step("Открыть тендер 8", () -> service.getById(8L));
        var events = Allure.step("Открыть историю тендера 8", () -> service.listHistory(8L, 0, 10));
        // Проверка результатов, фильтров и подстановки победителя.
        equal("Проверить список", list, listed); equal("Проверить карточку", card, found); equal("Проверить историю", history, events);
        Allure.step("Проверить нормализованный поиск, победителя и домен истории", () -> {
            verify(repository).search("доставка", "AWAITING_DELIVERY", "NEURALYZER", 42L, 9L, PageRequest.of(0, 10));
            verify(mapper).toListResponse(page, Map.of(8L, 3L)); verify(mapper).toResponse(entity, 3L);
            verify(historyReader).read(EntityType.TENDER, 8L, 0, 10, TenderHistorySnapshot.class);
        });
    }

    @Test
    @DisplayName("История отсутствующего тендера не читается")
    void rejectsMissingTender() {
        // Подготовка данных.
        when(repository.findById(8L)).thenReturn(Optional.empty());
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться прочитать историю отсутствующего тендера", () -> assertThrows(
                BaseException.class, () -> service.listHistory(8L, 0, 10)));
        // Проверка отказа.
        equal("Проверить отсутствие тендера", "tender.not_found", error.getMessage());
        Allure.step("Проверить отсутствие чтения истории", () -> verifyNoInteractions(historyReader, mapper));
    }

    private TenderEntity savedTender() {
        ArgumentCaptor<TenderEntity> captor = ArgumentCaptor.forClass(TenderEntity.class);
        Allure.step("Получить сохранённый тендер", () -> verify(repository).saveAndFlush(captor.capture()));
        return captor.getValue();
    }

    private void mutable(TenderEntity entity) {
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
    }

    private TenderEntity tender(TenderStatus status) {
        var entity = new TenderEntity(); entity.setId(8L); entity.setStatus(status); entity.setCreatedByUserId(5L);
        entity.setIncidentId(42L); entity.setEquipmentType(EquipmentType.NEURALYZER); entity.setQuantity(2); return entity;
    }

    private SaveTenderRequest request() {
        return new SaveTenderRequest().equipmentType(EquipmentTypeApi.NEURALYZER).quantity(2)
                .incidentId(42L).conditions("  Доставка на склад  ");
    }

    private void assertRejected(BaseException error, String message) {
        exception(error); equal("Проверить причину отказа", message, error.getMessage());
        Allure.step("Проверить отсутствие сохранения и истории тендера", () -> {
            verify(repository, never()).saveAndFlush(any()); verifyNoInteractions(historyService, chronoService, dbQueueService);
        });
    }
}
