package gov.mib.aims.backend.services.incident;

import com.fasterxml.jackson.databind.JsonNode;
import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.entity.MonitoringAlertEntity;
import gov.mib.aims.backend.generated.model.CreateIncidentRequest;
import gov.mib.aims.backend.generated.model.UpdateIncidentRequest;
import gov.mib.aims.backend.generated.model.SetIncidentResponsibleRequest;
import gov.mib.aims.backend.generated.model.SetIncidentExecutorsRequest;
import gov.mib.aims.backend.generated.model.IncidentListResponse;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.MonitoringAlertStatus;
import gov.mib.aims.backend.model.Role;
import java.util.List;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.generated.model.ChangeIncidentStatusRequest;
import gov.mib.aims.backend.generated.model.IncidentStatusApi;
import gov.mib.aims.backend.generated.model.IncidentResponse;
import gov.mib.aims.backend.generated.model.LinkIncidentAlienRequest;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.AlienRepository;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.repository.MonitoringAlertRepository;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.incident.status.IncidentStatusWorkflow;
import gov.mib.aims.backend.services.mapping.IncidentInputMapper;
import gov.mib.aims.backend.services.mapping.IncidentMapper;
import gov.mib.aims.backend.services.validation.AttachmentValidator;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Optional;
import java.util.function.Supplier;

import static gov.mib.aims.backend.support.FunctionalTestFixtures.NOW;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.incident;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.exception;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.AllureTestDataWriter.text;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentServiceImpl")
class IncidentServiceImplTest extends BaseFunctionalTest {

    @Mock private IncidentRepository incidents;
    @Mock private MonitoringAlertRepository alerts;
    @Mock private AlienRepository aliens;
    @Mock private AppUserRepository users;
    @Mock private CurrentUserService currentUser;
    @Mock private IncidentHistoryService history;
    @Mock private IncidentInputMapper inputMapper;
    @Mock private IncidentStatusWorkflow workflow;
    @Mock private IncidentCommentService comments;
    @Mock private ExecutorAssignmentNotifier notifier;
    @Mock private AttachmentValidator attachments;
    @Mock private IncidentMapper mapper;
    @Mock private ChronoService time;
    @InjectMocks private IncidentServiceImpl service;
    private IncidentEntity entity;
    private JsonNode before;

    @Test
    @Story("Классификация инопланетянина")
    @DisplayName("Существующий вид привязывается к готовому к анализу инциденту")
    @Description("К инциденту, готовому к анализу, привязывается выбранный вид из справочника.")
    void shouldLinkAlienForIncidentReadyForAnalysis() {
        // Подготовка исходных данных и поведения зависимостей.
        prepare(IncidentStatus.READY_FOR_ANALYSIS, "IncidentServiceImpl.linkAlien");
        LinkIncidentAlienRequest request = new LinkIncidentAlienRequest().alienId(100L);
        snapshot("Запрос привязки", request);
        when(aliens.existsById(100L)).thenReturn(true);
        when(incidents.save(any())).thenAnswer(call -> call.getArgument(0));
        when(time.localDateTimeNow()).thenReturn(NOW);
        IncidentResponse mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(any())).thenReturn(mapped);

        // Вызов проверяемого метода.
        IncidentResponse response = act("Привязать вид 100 к инциденту 42 в статусе READY_FOR_ANALYSIS",
                () -> service.linkAlien(42L, request));

        // Проверки результата, сохранённого состояния и вызовов зависимостей.
        snapshot("Ответ сервиса", response);
        ArgumentCaptor<IncidentEntity> captured = ArgumentCaptor.forClass(IncidentEntity.class);
        Allure.step("Проверить сохранение и историю", () -> {
            verify(incidents, times(1)).save(captured.capture());
            verify(history, times(1)).record(same(captured.getValue()));
            verify(mapper).toResponse(same(captured.getValue()));
        });
        IncidentEntity expected = incident(IncidentStatus.READY_FOR_ANALYSIS);
        expected.setAlienId(100L);
        expected.setUpdatedAt(NOW);
        assertAll(
                () -> equal("Сравнить сохраняемые бизнес-поля с ожидаемым инцидентом", expected, captured.getValue()),
                () -> Allure.step("Проверить возврат ответа маппера", () -> assertSame(mapped, response))
        );
    }

    @Test
    @Story("Классификация инопланетянина")
    @DisplayName("Привязка вида отклоняется для черновика")
    @Description("Предпринимается привязка вида к инциденту, который ещё находится в состоянии черновика.")
    void shouldRejectAlienLinkForDraftIncident() {
        // Подготовка исходных данных и поведения зависимостей.
        prepare(IncidentStatus.DRAFT, "IncidentServiceImpl.linkAlien");
        LinkIncidentAlienRequest request = new LinkIncidentAlienRequest().alienId(100L);
        snapshot("Запрос привязки", request);

        // Вызов проверяемого метода.
        BaseException error = act("Попытаться привязать вид 100 к инциденту 42 в статусе DRAFT",
                () -> assertThrows(BaseException.class, () -> service.linkAlien(42L, request)));

        // Проверки отказа и отсутствия побочных изменений.
        assertRejected(error, 400, "incident.invalid_alien_link");
        Allure.step("Проверить отсутствие поиска вида", () -> verifyNoInteractions(aliens));
    }

    @Test
    @Story("Классификация инопланетянина")
    @DisplayName("Привязка неизвестного вида отклоняется")
    @Description("К инциденту, готовому к анализу, пытаются привязать отсутствующий в справочнике вид.")
    void shouldRejectLinkToUnknownAlien() {
        // Подготовка исходных данных и поведения зависимостей.
        prepare(IncidentStatus.READY_FOR_ANALYSIS, "IncidentServiceImpl.linkAlien");
        LinkIncidentAlienRequest request = new LinkIncidentAlienRequest().alienId(100L);
        snapshot("Запрос привязки", request);
        when(aliens.existsById(100L)).thenReturn(false);

        // Вызов проверяемого метода.
        BaseException error = act("Попытаться привязать неизвестный вид 100 к инциденту 42",
                () -> assertThrows(BaseException.class, () -> service.linkAlien(42L, request)));

        // Проверки отказа и отсутствия побочных изменений.
        assertRejected(error, 404, "alien.not_found");
    }

    @Test
    @Story("Назначение ответственных")
    @DisplayName("Новый статус сохраняется перед историей и post-action")
    @Description("Подготовленный инцидент переводится в готовность к выполнению с обработкой уведомлений.")
    void shouldSaveStatusBeforeHistoryAndPostAction() {
        // Подготовка исходных данных и поведения зависимостей.
        prepare(IncidentStatus.PREPARATION_FOR_EXECUTION, "IncidentServiceImpl.changeStatus");
        IncidentEntity changed = incident(IncidentStatus.PREPARED_FOR_EXECUTION);
        changed.setUpdatedAt(NOW);
        IncidentEntity saved = incident(IncidentStatus.PREPARED_FOR_EXECUTION);
        saved.setUpdatedAt(NOW.plusNanos(1_000));
        String comment = "Готов к выполнению";
        ChangeIncidentStatusRequest request = new ChangeIncidentStatusRequest().status(IncidentStatusApi.PREPARED_FOR_EXECUTION)
                .comment(comment);
        snapshot("Запрос смены статуса", request);
        snapshot("Результат, возвращаемый сохранением", saved);
        when(mapper.toModelStatus(IncidentStatusApi.PREPARED_FOR_EXECUTION))
                .thenReturn(IncidentStatus.PREPARED_FOR_EXECUTION);
        when(workflow.changeStatus(entity, IncidentStatus.PREPARED_FOR_EXECUTION, comment)).thenReturn(changed);
        when(incidents.save(changed)).thenReturn(saved);
        IncidentResponse mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(saved)).thenReturn(mapped);

        // Вызов проверяемого метода.
        IncidentResponse response = act("Перевести инцидент 42 из PREPARATION_FOR_EXECUTION в PREPARED_FOR_EXECUTION",
                () -> service.changeStatus(42L, request));

        // Проверки результата, порядка сохранения и вызовов зависимостей.
        snapshot("Ответ сервиса", response);
        ArgumentCaptor<IncidentEntity> captured = ArgumentCaptor.forClass(IncidentEntity.class);
        Allure.step("Проверить порядок save → история → post-action", () -> {
            InOrder order = inOrder(incidents, history, workflow);
            order.verify(workflow).changeStatus(entity, IncidentStatus.PREPARED_FOR_EXECUTION, comment);
            order.verify(incidents).save(captured.capture());
            order.verify(history).record(same(saved));
            order.verify(workflow).afterSave(same(saved), eq(IncidentStatus.PREPARATION_FOR_EXECUTION), eq(comment));
            verify(incidents, times(1)).save(changed);
            verify(history, times(1)).record(same(saved));
            verify(workflow, times(1))
                    .afterSave(same(saved), eq(IncidentStatus.PREPARATION_FOR_EXECUTION), eq(comment));
            verify(comments, times(1)).createFromStatusChange(42L, comment);
            verify(mapper).toResponse(same(saved));
        });
        assertAll(
                () -> equal("Сравнить сохраняемый статус с PREPARED_FOR_EXECUTION",
                        IncidentStatus.PREPARED_FOR_EXECUTION,
                        captured.getValue().getStatus()),
                () -> equal("Сравнить сохраняемое время изменения с фиксированным временем",
                        NOW, captured.getValue().getUpdatedAt()),
                () -> Allure.step("Проверить возврат ответа маппера сохранённого инцидента",
                        () -> assertSame(mapped, response))
        );
    }

    @Test
    @Story("Назначение ответственных")
    @DisplayName("Отклонённый переход останавливает сохранение, историю и уведомление")
    @Description("Предпринимается перевод инцидента в готовность к выполнению без выполнения условий подготовки.")
    void shouldStopStatusChangeWhenWorkflowRejectsTransition() {
        // Подготовка исходных данных и поведения зависимостей.
        prepare(IncidentStatus.PREPARATION_FOR_EXECUTION, "IncidentServiceImpl.changeStatus");
        ChangeIncidentStatusRequest request = new ChangeIncidentStatusRequest().status(IncidentStatusApi.PREPARED_FOR_EXECUTION)
                .comment("Проверить готовность");
        snapshot("Запрос смены статуса", request);
        when(mapper.toModelStatus(IncidentStatusApi.PREPARED_FOR_EXECUTION))
                .thenReturn(IncidentStatus.PREPARED_FOR_EXECUTION);
        when(workflow.changeStatus(entity, IncidentStatus.PREPARED_FOR_EXECUTION, request.getComment()))
                .thenThrow(Errors.validationError("Responsible agent must be assigned"));

        // Вызов проверяемого метода.
        BaseException error = act("Попытаться перевести инцидент 42 в PREPARED_FOR_EXECUTION при отказе workflow",
                () -> assertThrows(BaseException.class, () -> service.changeStatus(42L, request)));

        // Проверки отказа и отсутствия побочных изменений.
        assertRejected(error, 400, "validation.error");
        Allure.step("Проверить отсутствие post-action и комментария", () -> {
            verify(workflow, never()).afterSave(any(), any(), any());
            verifyNoInteractions(comments);
        });
    }

    @Test
    @DisplayName("Новый инцидент связывает событие мониторинга и записывает снимок черновика")
    void createsDraftFromMonitoringAlert() {
        // Подготовка запроса, нормализованных сведений и свободного события мониторинга.
        var request = new CreateIncidentRequest().attachmentFileIds(List.of(101L)).monitoringAlertId(11L);
        var details = new IncidentDetails(IncidentEventType.CONTACT_SUSPECT, "Москва", NOW, "Объект", 0);
        when(inputMapper.from(request)).thenReturn(details);
        var alert = MonitoringAlertEntity.builder().id(11L).status(MonitoringAlertStatus.NEW).build();
        when(alerts.findByIdForUpdate(11L)).thenReturn(Optional.of(alert));
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        when(time.localDateTimeNow()).thenReturn(NOW);
        when(incidents.save(any())).thenAnswer(call -> { IncidentEntity saved = call.getArgument(0); saved.setId(42L); return saved; });
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        snapshot("Запрос создания", request);
        // Действие.
        var result = Allure.step("Создать инцидент из события мониторинга", () -> service.create(request));
        // Проверка созданного черновика и обновлённого события.
        var captured = ArgumentCaptor.forClass(IncidentEntity.class);
        verify(incidents).save(captured.capture());
        var saved = captured.getValue();
        equal("Сравнить статус черновика с ожидаемым результатом", IncidentStatus.DRAFT, saved.getStatus());
        equal("Проверить применение основных сведений", true, details.matches(saved));
        equal("Сравнить файлы черновика с ожидаемым результатом", List.of(101L), saved.getAttachmentFileIds());
        equal("Проверить отсутствие исполнителей в черновике", List.of(), saved.getExecutorUserIds());
        equal("Сравнить автора черновика с ожидаемым результатом", 7L, saved.getCreatedByUserId());
        equal("Сравнить источник мониторинга с ожидаемым результатом", 11L, saved.getMonitoringAlertId());
        equal("Сравнить время создания с ожидаемым результатом", NOW, saved.getCreatedAt());
        equal("Сравнить время изменения с ожидаемым результатом", NOW, saved.getUpdatedAt());
        equal("Проверить связь события с инцидентом", 42L, alert.getIncidentId());
        equal("Сравнить статус события с ожидаемым результатом", MonitoringAlertStatus.INCIDENT_CREATED, alert.getStatus());
        equal("Сравнить ответ создания с ожидаемым результатом", mapped, result);
        verify(attachments).assertAllExist(List.of(101L));
        verify(alerts).save(alert);
        verify(history).record(saved);
    }

    @Test
    @DisplayName("Создание без мониторинга не обращается к событиям")
    void createsWithoutMonitoringAlert() {
        // Подготовка самостоятельного запроса.
        var request = new CreateIncidentRequest().attachmentFileIds(List.of());
        when(inputMapper.from(request)).thenReturn(new IncidentDetails(IncidentEventType.CONTACT_SUSPECT, "Москва", NOW, "Объект", 0));
        when(incidents.save(any())).thenAnswer(call -> call.getArgument(0));
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        // Действие.
        var result = Allure.step("Создать самостоятельный инцидент", () -> service.create(request));
        // Проверка отсутствующей связи и ответа.
        var captured = ArgumentCaptor.forClass(IncidentEntity.class);
        verify(incidents).save(captured.capture());
        equal("Проверить отсутствие связи с мониторингом", null, captured.getValue().getMonitoringAlertId());
        equal("Сравнить ответ создания с ожидаемым результатом", mapped, result);
        verifyNoInteractions(alerts);
        verify(history).record(captured.getValue());
    }

    @Test
    @DisplayName("Уже связанное событие мониторинга не создаёт второй инцидент")
    void rejectsConsumedMonitoringAlert() {
        // Подготовка использованного события.
        var request = new CreateIncidentRequest().attachmentFileIds(List.of()).monitoringAlertId(11L);
        when(inputMapper.from(request)).thenReturn(new IncidentDetails(IncidentEventType.CONTACT_SUSPECT, "Москва", NOW, "Объект", 0));
        var alert = MonitoringAlertEntity.builder().id(11L).status(MonitoringAlertStatus.INCIDENT_CREATED).incidentId(9L).build();
        when(alerts.findByIdForUpdate(11L)).thenReturn(Optional.of(alert));
        var initial = snapshot("Использованное событие", alert);
        // Действие.
        var error = Allure.step("Создать второй инцидент для события", () -> assertThrows(BaseException.class, () -> service.create(request)));
        // Проверка конфликта и отсутствия записей.
        equal("Сравнить код отказа привязки события с 400", 400, error.getCode());
        equal("Сравнить причину отказа с monitoring_alert.not_linkable", "monitoring_alert.not_linkable", error.getMessage());
        equal("Проверить неизменность события", initial, snapshot("После отказа", alert));
        verify(incidents, never()).save(any());
        verify(alerts, never()).save(any());
        verifyNoInteractions(history, mapper, time, currentUser);
    }

    @Test
    @DisplayName("Изменение черновика сохраняет сведения и объединённые вложения")
    void updatesDraftAndAttachments() {
        // Подготовка черновика, новых сведений и результата проверки вложений.
        prepare(IncidentStatus.DRAFT, "IncidentServiceImpl.update");
        var request = new UpdateIncidentRequest().additionalAttachmentFileIds(List.of(103L));
        var details = new IncidentDetails(IncidentEventType.ATTACK_ON_PEOPLE, "Казань", NOW, "Нападение", 2);
        when(attachments.merge(List.of(101L, 102L), List.of(103L), 10)).thenReturn(List.of(101L, 102L, 103L));
        when(inputMapper.from(request)).thenReturn(details);
        when(incidents.save(entity)).thenReturn(entity);
        when(time.localDateTimeNow()).thenReturn(NOW);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var result = act("Обновить черновик", () -> service.update(42L, request));
        // Проверка сохраняемого состояния и ответа.
        equal("Проверить обновление основных сведений", true, details.matches(entity));
        equal("Сравнить объединённые вложения с ожидаемым результатом", List.of(101L, 102L, 103L), entity.getAttachmentFileIds());
        equal("Сравнить время изменения с ожидаемым результатом", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ изменения с ожидаемым результатом", mapped, result);
        verify(incidents).save(entity);
        verify(history).record(entity);
    }

    @Test
    @DisplayName("Изменение только основных сведений сохраняется без добавления вложений")
    void updatesOnlyDetails() {
        // Подготовка черновика и изменённых сведений с прежним набором вложений.
        prepare(IncidentStatus.DRAFT, "IncidentServiceImpl.update");
        var originalAttachments = List.copyOf(entity.getAttachmentFileIds());
        var request = new UpdateIncidentRequest().additionalAttachmentFileIds(List.of());
        var details = new IncidentDetails(IncidentEventType.ATTACK_ON_PEOPLE, "Казань", NOW, "Нападение", 2);
        when(attachments.merge(originalAttachments, List.of(), 10)).thenReturn(originalAttachments);
        when(inputMapper.from(request)).thenReturn(details);
        when(incidents.save(entity)).thenReturn(entity);
        when(time.localDateTimeNow()).thenReturn(NOW);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        snapshot("Новые основные сведения", details);

        // Действие.
        var result = act("Обновить только основные сведения черновика", () -> service.update(42L, request));

        // Проверка сохранения сведений, прежних вложений и истории.
        equal("Проверить применение новых основных сведений", true, details.matches(entity));
        equal("Сравнить вложения с прежним набором", originalAttachments, entity.getAttachmentFileIds());
        equal("Сравнить время изменения с фиксированным временем", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ изменения с ответом маппера", mapped, result);
        verify(incidents).save(entity);
        verify(history).record(entity);
    }

    @Test
    @DisplayName("Добавление только вложений сохраняется без изменения основных сведений")
    void updatesOnlyAttachments() {
        // Подготовка черновика с прежними сведениями и одним новым вложением.
        prepare(IncidentStatus.DRAFT, "IncidentServiceImpl.update");
        var details = new IncidentDetails(entity.getEventType(), entity.getLocation(), entity.getDetectedAt(),
                entity.getDescription(), entity.getVictimCount());
        var request = new UpdateIncidentRequest().additionalAttachmentFileIds(List.of(103L));
        var mergedAttachments = List.of(101L, 102L, 103L);
        when(attachments.merge(List.of(101L, 102L), List.of(103L), 10)).thenReturn(mergedAttachments);
        when(inputMapper.from(request)).thenReturn(details);
        when(incidents.save(entity)).thenReturn(entity);
        when(time.localDateTimeNow()).thenReturn(NOW);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        snapshot("Прежние основные сведения", details);

        // Действие.
        var result = act("Добавить вложение без изменения основных сведений", () -> service.update(42L, request));

        // Проверка нового набора вложений, неизменности сведений и записи истории.
        equal("Сравнить вложения с объединённым набором", mergedAttachments, entity.getAttachmentFileIds());
        equal("Проверить сохранение основных сведений", true, details.matches(entity));
        equal("Сравнить время изменения с фиксированным временем", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ изменения с ответом маппера", mapped, result);
        verify(incidents).save(entity);
        verify(history).record(entity);
    }

    @Test
    @DisplayName("Повтор одинаковых сведений не создаёт запись и историю")
    void skipsUnchangedUpdate() {
        // Подготовка неизменённого запроса в стадии уточнения.
        prepare(IncidentStatus.CLARIFICATION_REQUIRED, "IncidentServiceImpl.update");
        var request = new UpdateIncidentRequest().additionalAttachmentFileIds(List.of());
        when(attachments.merge(entity.getAttachmentFileIds(), List.of(), 10)).thenReturn(List.of(101L, 102L));
        when(inputMapper.from(request)).thenReturn(new IncidentDetails(entity.getEventType(), entity.getLocation(),
                entity.getDetectedAt(), entity.getDescription(), entity.getVictimCount()));
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var result = act("Повторить неизменённые сведения", () -> service.update(42L, request));
        // Проверка ответа и отсутствия записи.
        equal("Сравнить ответ чтения текущего состояния с ожидаемым результатом", mapped, result);
        equal("Проверить неизменность инцидента", before, snapshot("После повтора", entity));
        verify(incidents, never()).save(any());
        verifyNoInteractions(history, time);
    }

    @Test
    @DisplayName("Изменение сведений исполняемого инцидента отклоняется")
    void rejectsUpdateDuringExecution() {
        // Подготовка исполняемого инцидента.
        prepare(IncidentStatus.EXECUTING, "IncidentServiceImpl.update");
        // Действие.
        var error = act("Изменить исполняемый инцидент", () -> assertThrows(BaseException.class,
                () -> service.update(42L, new UpdateIncidentRequest())));
        // Проверка отказа до нормализации и сохранения.
        assertRejected(error, 409, "incident.conflict");
        verifyNoInteractions(inputMapper, attachments);
    }

    @Test
    @DisplayName("Назначение и снятие ответственного сохраняются с историей")
    void setsAndClearsResponsible() {
        // Подготовка доступного для назначения инцидента и агента.
        prepare(IncidentStatus.READY_FOR_EXECUTION, "IncidentServiceImpl.setResponsible");
        when(users.existsById(7L)).thenReturn(true);
        when(users.hasRole(7L, Role.AGENT.getCode())).thenReturn(true);
        when(incidents.save(entity)).thenReturn(entity);
        when(time.localDateTimeNow()).thenReturn(NOW);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие назначения.
        var assigned = act("Назначить ответственного агента", () -> service.setResponsible(42L, new SetIncidentResponsibleRequest().userId(7L)));
        // Проверка назначения.
        equal("Сравнить ответственного агента с ожидаемым результатом", 7L, entity.getResponsibleUserId());
        equal("Сравнить время назначения с ожидаемым результатом", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ назначения с ожидаемым результатом", mapped, assigned);
        // Действие снятия назначения.
        var cleared = act("Снять ответственного", () -> service.setResponsible(42L, new SetIncidentResponsibleRequest().userId(null)));
        // Проверка снятия и записей.
        equal("Проверить снятие ответственного", null, entity.getResponsibleUserId());
        equal("Сравнить ответ снятия с ожидаемым результатом", mapped, cleared);
        verify(incidents, times(2)).save(entity);
        verify(history, times(2)).record(entity);
        verify(users, times(1)).existsById(7L);
    }

    @Test
    @DisplayName("Набор исполнителей сохраняется, уведомляются только новые агенты")
    void assignsExecutorsAndNotifiesOnlyNew() {
        // Подготовка существующего назначения и двух допустимых агентов.
        prepare(IncidentStatus.PREPARATION_FOR_EXECUTION, "IncidentServiceImpl.setExecutors");
        entity.setExecutorUserIds(List.of(7L));
        for (Long userId : List.of(7L, 8L)) {
            when(users.existsById(userId)).thenReturn(true);
            when(users.hasRole(userId, Role.AGENT.getCode())).thenReturn(true);
        }
        when(time.localDateTimeNow()).thenReturn(NOW);
        when(incidents.save(entity)).thenReturn(entity);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var result = act("Назначить прежнего и нового исполнителя", () -> service.setExecutors(42L,
                new SetIncidentExecutorsRequest().userIds(List.of(7L, 8L))));
        // Проверка состояния, результата и содержимого уведомления.
        equal("Сравнить список исполнителей с ожидаемым результатом", List.of(7L, 8L), entity.getExecutorUserIds());
        equal("Сравнить время изменения с ожидаемым результатом", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ назначения с ожидаемым результатом", mapped, result);
        verify(incidents).save(entity);
        verify(history).record(entity);
        verify(notifier).notifyNewExecutors(42L, List.of(8L));
    }

    @Test
    @DisplayName("Пользователь без роли агента не назначается исполнителем")
    void rejectsNonAgentExecutor() {
        // Подготовка пользователя без роли агента.
        prepare(IncidentStatus.READY_FOR_EXECUTION, "IncidentServiceImpl.setExecutors");
        when(users.existsById(7L)).thenReturn(true);
        // Действие.
        var error = act("Назначить пользователя без роли агента", () -> assertThrows(BaseException.class,
                () -> service.setExecutors(42L, new SetIncidentExecutorsRequest().userIds(List.of(7L)))));
        // Проверка отказа без записи и уведомления.
        assertRejected(error, 400, "user.not_agent");
        verifyNoInteractions(notifier);
    }

    @Test
    @DisplayName("Отсутствующий агент и неподходящая стадия не допускают назначений")
    void rejectsMissingUserAndWrongAssignmentStage() {
        // Подготовка инцидента на стадии подготовки и отсутствующего пользователя.
        prepare(IncidentStatus.PREPARATION_FOR_EXECUTION, "IncidentServiceImpl.setResponsible");
        // Действие.
        var missing = act("Назначить отсутствующего ответственного", () -> assertThrows(BaseException.class,
                () -> service.setResponsible(42L, new SetIncidentResponsibleRequest().userId(99L))));
        // Проверка отсутствия пользователя без записи.
        assertRejected(missing, 404, "user.not_found");
        verify(users, never()).hasRole(eq(99L), any());
        // Подготовка стадии исполнения и действие.
        entity.setStatus(IncidentStatus.EXECUTING);
        before = snapshot("Инцидент на исполнении", entity);
        var invalid = act("Назначить исполнителей во время исполнения", () -> assertThrows(BaseException.class,
                () -> service.setExecutors(42L, new SetIncidentExecutorsRequest().userIds(List.of(7L)))));
        // Проверка стадии без проверки пользователей и уведомлений.
        assertRejected(invalid, 400, "incident.invalid_assignment");
        verify(users, never()).existsById(7L);
        verifyNoInteractions(notifier);
    }

    @Test
    @DisplayName("Отсутствующий список исполнителей очищает назначения и не добавляет получателей")
    void clearsExecutors() {
        // Подготовка существующих назначений.
        prepare(IncidentStatus.PREPARATION_FOR_EXECUTION, "IncidentServiceImpl.setExecutors");
        entity.setExecutorUserIds(null);
        when(time.localDateTimeNow()).thenReturn(NOW);
        when(incidents.save(entity)).thenReturn(entity);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var response = act("Очистить список исполнителей", () -> service.setExecutors(42L, new SetIncidentExecutorsRequest().userIds(null)));
        // Проверка пустого состояния и пустого набора новых получателей.
        equal("Проверить отсутствие исполнителей", List.of(), entity.getExecutorUserIds());
        equal("Сравнить время очистки с ожидаемым результатом", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ очистки с ожидаемым результатом", mapped, response);
        verify(history).record(entity);
        verify(notifier).notifyNewExecutors(42L, List.of());
        verifyNoInteractions(users);
    }

    @Test
    @DisplayName("Список и карточка возвращают результаты маппера, отсутствующая карточка отклоняется")
    void listsAndReadsIncidents() {
        // Подготовка страницы и отдельного инцидента.
        var stored = incident(IncidentStatus.DRAFT);
        var page = new PageImpl<>(List.of(stored));
        when(incidents.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 5))).thenReturn(page);
        when(incidents.findById(42L)).thenReturn(Optional.of(stored));
        var list = new IncidentListResponse();
        var item = new IncidentResponse().id(42L);
        when(mapper.toListResponse(page)).thenReturn(list);
        when(mapper.toResponse(stored)).thenReturn(item);
        // Действие.
        var listed = Allure.step("Прочитать список инцидентов", () -> service.list(0, 5));
        var found = Allure.step("Прочитать карточку инцидента", () -> service.getById(42L));
        var missing = Allure.step("Прочитать отсутствующую карточку", () -> assertThrows(BaseException.class, () -> service.getById(99L)));
        // Проверка результатов чтения.
        equal("Сравнить список инцидентов с ожидаемым результатом", list, listed);
        equal("Сравнить карточку инцидента с ожидаемым результатом", item, found);
        equal("Сравнить причину отсутствия карточки с ожидаемым результатом", "incident.not_found", missing.getMessage());
    }

    private void prepare(IncidentStatus status, String method) {
        Allure.parameter("Проверяемый метод", method);
        entity = incident(status);
        before = snapshot("Исходный инцидент", entity);
        when(incidents.findByIdForUpdate(42L)).thenReturn(Optional.of(entity));
    }

    private <T> T act(String actionName, Supplier<T> action) {
        return Allure.step(actionName, () -> {
            try {
                return action.get();
            } finally {
                snapshot("Инцидент после действия", entity);
                text("Вызовы зависимостей", mockingDetails(incidents).printInvocations()
                        + mockingDetails(history).printInvocations() + mockingDetails(workflow).printInvocations());
            }
        });
    }

    private void assertRejected(BaseException error, int code, String message) {
        exception(error);
        assertAll(
                () -> equal("Сравнить код отказа с " + code, code, error.getCode()),
                () -> equal("Сравнить причину отказа с " + message, message, error.getMessage()),
                () -> equal("Сравнить состояние инцидента после отказа с исходным",
                        before, snapshot("Проверяемое состояние", entity)),
                () -> Allure.step("Проверить отсутствие записи", () -> {
                    verify(incidents, never()).save(any());
                    verifyNoInteractions(history);
                })
        );
    }
}
