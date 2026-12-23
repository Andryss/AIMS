package gov.mib.aims.backend.services.detention;

import gov.mib.aims.backend.entity.DetentionRequestEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.*;
import gov.mib.aims.backend.repository.*;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyDetentionRequestCreatedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyDetentionRequestCreatedProcessor;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.DetentionRequestMapper;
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
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.incident;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с заключениями")
@DisplayName("Тестирование класса DetentionRequestServiceImpl")
class DetentionRequestServiceImplTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private DetentionRequestRepository repository;
    @Mock private IncidentRepository incidentRepository;
    @Mock private AlienRepository alienRepository;
    @Mock private HistoryReader historyReader;
    @Mock private EntityHistoryService historyService;
    @Mock private CurrentUserService currentUserService;
    @Mock private DetentionRequestMapper mapper;
    @Mock private DetentionRequestWorkflow workflow;
    @Mock private ChronoService chronoService;
    @Mock private DbQueueService dbQueueService;
    @InjectMocks private DetentionRequestServiceImpl service;

    @Test
    @DisplayName("Новая заявка сохраняет нормализованные сведения, автора и снимок истории")
    void createsRequest() {
        // Подготовка данных.
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        when(alienRepository.existsById(3L)).thenReturn(true);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(chronoService.now()).thenReturn(NOW);
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            DetentionRequestEntity entity = call.getArgument(0); entity.setId(8L); return entity;
        });
        var mapped = new DetentionRequestResponse().id(8L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Создать заявку на заключение субъекта на десять дней", () -> service.create(request()));
        // Проверка сохранённой сущности и аудита.
        ArgumentCaptor<DetentionRequestEntity> saved = ArgumentCaptor.forClass(DetentionRequestEntity.class);
        Allure.step("Получить сохранённую заявку", () -> verify(repository).saveAndFlush(saved.capture()));
        var entity = saved.getValue(); snapshot("Созданная заявка", entity);
        equal("Проверить имя субъекта", "Субъект", entity.getSubjectName());
        equal("Проверить описание субъекта", "Описание", entity.getSubjectDescription());
        equal("Проверить связанную запись справочника", 3L, entity.getAlienId());
        equal("Проверить срок", 10, entity.getDurationDays());
        equal("Проверить основание", 42L, entity.getIncidentId());
        equal("Проверить автора", 5L, entity.getCreatedByUserId());
        equal("Проверить начальный статус", DetentionRequestStatus.NEW, entity.getStatus());
        equal("Проверить дату изменения", NOW, entity.getUpdatedAt());
        equal("Проверить ответ", mapped, result);
        assertHistory(mapped, "Причина");
        ArgumentCaptor<NotifyDetentionRequestCreatedPayload> payload =
                ArgumentCaptor.forClass(NotifyDetentionRequestCreatedPayload.class);
        Allure.step("Проверить постановку уведомления о новой заявке на заключение", () -> verify(dbQueueService)
                .produceTask(eq(NotifyDetentionRequestCreatedProcessor.class), payload.capture()));
        equal("Проверить идентификатор заявки в уведомлении", 8L, payload.getValue().getDetentionRequestId());
    }

    @Test
    @DisplayName("Автор новой заявки меняет сведения и срок с обоснованием")
    void authorUpdatesRequest() {
        // Подготовка данных.
        var entity = entity();
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(alienRepository.existsById(3L)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Продлить срок заключения с обоснованием", () -> service.update(8L, request().durationDays(20)));
        // Проверка состояния.
        snapshot("Изменённая заявка", entity);
        equal("Проверить срок после изменения", 20, entity.getDurationDays());
        equal("Проверить нормализованное имя", "Субъект", entity.getSubjectName());
        equal("Проверить дату обновления", NOW, entity.getUpdatedAt());
        Allure.step("Проверить сохранение управляемой заявки", () -> verify(repository).saveAndFlush(entity));
        Allure.step("Проверить отсутствие повторного уведомления о создании", () -> verifyNoInteractions(dbQueueService));
    }

    @Test
    @DisplayName("Изменение срока без причины отклоняется до изменения субъекта")
    void rejectsDurationChangeWithoutReason() {
        // Подготовка данных.
        var entity = entity(); var before = snapshot("Исходная заявка", entity);
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить срок без причины", () -> assertThrows(BaseException.class,
                () -> service.update(8L, request().durationDays(20).comment(" "))));
        // Проверка отказа.
        assertRejected(error, "validation.error");
        equal("Проверить сохранение исходного состояния", before, snapshot("Заявка после отказа", entity));
        Allure.step("Проверить отсутствие обращения к справочнику", () -> verifyNoInteractions(alienRepository));
    }

    @Test
    @DisplayName("Без права обработки нельзя менять сведения принятой заявки")
    void rejectsEditingAcceptedRequestWithoutPermission() {
        // Подготовка данных.
        var entity = entity(); entity.setStatus(DetentionRequestStatus.ACCEPTED);
        var before = snapshot("Принятая заявка", entity);
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить принятую заявку без полномочий", () -> assertThrows(
                BaseException.class, () -> service.update(8L, request())));
        // Проверка отказа.
        assertRejected(error, "auth.access_denied");
        equal("Проверить неизменность принятой заявки", before, snapshot("Заявка после отказа", entity));
        Allure.step("Проверить отсутствие изменения сведений субъекта", () -> verifyNoInteractions(alienRepository, chronoService));
    }

    @Test
    @DisplayName("Заявку для завершённого инцидента создать нельзя")
    void rejectsClosedIncident() {
        // Подготовка данных.
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTION_COMPLETED)));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться создать заявку для завершённого инцидента", () ->
                assertThrows(BaseException.class, () -> service.create(request())));
        // Проверка отказа.
        assertRejected(error, "detention_request.conflict");
        Allure.step("Проверить отсутствие обработки субъекта", () -> verifyNoInteractions(alienRepository, currentUserService));
    }

    @Test
    @DisplayName("Ссылка на отсутствующего инопланетянина отклоняется до сохранения")
    void rejectsUnknownAlien() {
        // Подготовка данных.
        when(incidentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(incident(IncidentStatus.EXECUTING)));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться создать заявку с неизвестной записью справочника", () ->
                assertThrows(BaseException.class, () -> service.create(request())));
        // Проверка отказа.
        assertRejected(error, "alien.not_found");
    }

    @Test
    @DisplayName("Переход статуса вызывается с заявкой и сохраняет нормализованную причину в истории")
    void delegatesStatusChange() {
        // Подготовка данных.
        var entity = entity();
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity));
        var mapped = new DetentionRequestResponse().id(8L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        var request = new ChangeDetentionRequestStatusRequest().status(DetentionRequestStatusApi.ACCEPTED).comment("  Проверено  ");
        // Выполнение действия.
        var result = Allure.step("Принять заявку через workflow", () -> service.changeStatus(8L, request));
        // Проверка параметров, сохранения и аудита.
        equal("Проверить ответ", mapped, result);
        Allure.step("Проверить вызов workflow и сохранение", () -> {
            verify(workflow).changeStatus(entity, DetentionRequestStatus.ACCEPTED, "  Проверено  ");
            verify(repository).saveAndFlush(entity);
        });
        assertHistory(mapped, "Проверено");
    }

    @Test
    @DisplayName("Список, карточка и история используют нормализованный поиск и нужный домен")
    void readsViews() {
        // Подготовка данных.
        var entity = entity();
        Page<DetentionRequestEntity> page = new PageImpl<>(List.of(entity));
        var card = new DetentionRequestResponse().id(8L);
        var list = new DetentionRequestListResponse().items(List.of(card));
        Page<HistoryRecord<DetentionRequestHistorySnapshot>> historyPage = Page.empty();
        var history = new DetentionRequestHistoryListResponse().totalElements(0L);
        when(repository.search("субъект", 42L, "NEW", PageRequest.of(0, 10))).thenReturn(page);
        when(mapper.toListResponse(page)).thenReturn(list);
        when(repository.findById(8L)).thenReturn(Optional.of(entity));
        when(mapper.toResponse(entity)).thenReturn(card);
        when(historyReader.read(EntityType.DETENTION_REQUEST, 8L, 0, 10, DetentionRequestHistorySnapshot.class)).thenReturn(historyPage);
        when(mapper.toHistoryListResponse(historyPage)).thenReturn(history);
        // Выполнение действий.
        var listed = Allure.step("Найти новые заявки по субъекту", () -> service.list(" СУБЪЕКТ ", 42L, DetentionRequestStatusApi.NEW, 0, 10));
        var found = Allure.step("Открыть заявку 8", () -> service.getById(8L));
        var events = Allure.step("Открыть историю заявки 8", () -> service.listHistory(8L, 0, 10));
        // Проверка результатов и критериев чтения.
        equal("Проверить список", list, listed); equal("Проверить карточку", card, found); equal("Проверить историю", history, events);
        Allure.step("Проверить поиск и адрес истории", () -> {
            verify(repository).search("субъект", 42L, "NEW", PageRequest.of(0, 10));
            verify(historyReader).read(EntityType.DETENTION_REQUEST, 8L, 0, 10, DetentionRequestHistorySnapshot.class);
        });
    }

    @Test
    @DisplayName("История отсутствующей заявки не читается")
    void rejectsMissingRequest() {
        // Подготовка данных.
        when(repository.findById(8L)).thenReturn(Optional.empty());
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться открыть историю отсутствующей заявки", () ->
                assertThrows(BaseException.class, () -> service.listHistory(8L, 0, 10)));
        // Проверка отказа.
        equal("Проверить отсутствие заявки", "detention_request.not_found", error.getMessage());
        Allure.step("Проверить отсутствие чтения истории", () -> verifyNoInteractions(historyReader, mapper));
    }

    private void assertHistory(DetentionRequestResponse response, String comment) {
        ArgumentCaptor<DetentionRequestHistorySnapshot> history = ArgumentCaptor.forClass(DetentionRequestHistorySnapshot.class);
        Allure.step("Получить снимок истории", () -> verify(historyService).recordChange(
                eq(EntityType.DETENTION_REQUEST), eq(8L), history.capture()));
        equal("Проверить заявку в истории", response, history.getValue().getRequest());
        equal("Проверить комментарий в истории", comment, history.getValue().getTransitionComment());
    }

    private void assertRejected(BaseException error, String message) {
        exception(error); equal("Проверить причину отказа", message, error.getMessage());
        Allure.step("Проверить отсутствие сохранения и аудита", () -> {
            verify(repository, never()).saveAndFlush(any()); verifyNoInteractions(mapper, historyService, dbQueueService);
        });
    }

    private DetentionRequestEntity entity() {
        var entity = new DetentionRequestEntity(); entity.setId(8L); entity.setIncidentId(42L);
        entity.setStatus(DetentionRequestStatus.NEW); entity.setCreatedByUserId(5L); entity.setDurationDays(10); return entity;
    }

    private SaveDetentionRequest request() {
        return new SaveDetentionRequest().incidentId(42L).subjectName(" Субъект ").subjectDescription(" Описание ")
                .alienId(3L).durationDays(10).comment(" Причина ");
    }
}
