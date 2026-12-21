package gov.mib.aims.backend.services.monitoring;

import gov.mib.aims.backend.entity.MonitoringAlertEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.MonitoringAlertStatus;
import gov.mib.aims.backend.repository.MonitoringAlertRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyOperatorsMonitoringAlertPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyOperatorsMonitoringAlertProcessor;
import gov.mib.aims.backend.services.mapping.IncidentMapper;
import gov.mib.aims.backend.services.mapping.MonitoringAlertMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Map;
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

@Feature("Работа с мониторингом")
@DisplayName("Тестирование класса MonitoringAlertServiceImpl")
class MonitoringAlertServiceImplTest extends BaseFunctionalTest {
    @Mock private MonitoringAlertRepository alerts;
    @Mock private MonitoringAlertMapper mapper;
    @Mock private IncidentMapper incidents;
    @Mock private ObjectMapperWrapper json;
    @Mock private DbQueueService queue;
    @Mock private ChronoService time;
    @InjectMocks private MonitoringAlertServiceImpl service;

    @org.junit.jupiter.params.ParameterizedTest(name = "{displayName}: источник {0}")
    @org.junit.jupiter.params.provider.MethodSource("sourceSystems")
    @DisplayName("Приём события сохраняет нормализованные данные и создаёт задачу уведомления")
    void ingestsEvent(String sourceSystem, String expectedSource) {
        // Подготовка внешнего события и поведения зависимостей.
        var detectedAt = NOW.atOffset(java.time.ZoneOffset.UTC);
        var request = new IngestMonitoringEventRequest().externalEventId("  ext-42 ").sourceSystem(sourceSystem)
                .location("  Москва ").description("  Объект ").eventType(IncidentEventTypeApi.CONTACT_SUSPECT)
                .detectedAt(detectedAt).mediaUrls(List.of(java.net.URI.create("https://example.test/photo.png")));
        when(time.localDateTimeNow()).thenReturn(NOW);
        when(time.toLocalDateTime(detectedAt)).thenReturn(NOW);
        when(incidents.toModelEventType(IncidentEventTypeApi.CONTACT_SUSPECT)).thenReturn(IncidentEventType.CONTACT_SUSPECT);
        when(json.writeValueAsStringOrThrow(request)).thenReturn("raw");
        when(json.readMap("raw")).thenReturn(Map.of("externalEventId", "ext-42"));
        when(alerts.save(any())).thenAnswer(call -> { MonitoringAlertEntity entity = call.getArgument(0); entity.setId(11L); return entity; });
        var mapped = new MonitoringAlertResponse().id(11L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        snapshot("Событие мониторинга", request);
        // Действие.
        var result = Allure.step("Принять событие внешнего мониторинга", () -> service.ingest(request));
        // Проверка сохранённого состояния и уведомления.
        var captured = org.mockito.ArgumentCaptor.forClass(MonitoringAlertEntity.class);
        verify(alerts).existsByExternalEventId("ext-42");
        verify(alerts).save(captured.capture());
        var saved = captured.getValue();
        equal("Сравнить внешний идентификатор с ожидаемым результатом", "ext-42", saved.getExternalEventId());
        equal("Сравнить источник события с ожидаемым результатом", expectedSource, saved.getSourceSystem());
        equal("Сравнить статус нового события с ожидаемым результатом", MonitoringAlertStatus.NEW, saved.getStatus());
        equal("Сравнить место с ожидаемым результатом", "Москва", saved.getLocation());
        equal("Сравнить описание с ожидаемым результатом", "Объект", saved.getDescription());
        equal("Сравнить тип события с ожидаемым результатом", IncidentEventType.CONTACT_SUSPECT, saved.getEventType());
        equal("Сравнить время обнаружения с ожидаемым результатом", NOW, saved.getDetectedAt());
        equal("Сравнить время приёма с ожидаемым результатом", NOW, saved.getReceivedAt());
        equal("Сравнить время создания с ожидаемым результатом", NOW, saved.getCreatedAt());
        equal("Сравнить медиа с ожидаемым результатом", List.of("https://example.test/photo.png"), saved.getMediaUrls());
        equal("Сравнить исходный payload с ожидаемым результатом", Map.of("externalEventId", "ext-42"), saved.getRawPayload());
        var payload = org.mockito.ArgumentCaptor.forClass(NotifyOperatorsMonitoringAlertPayload.class);
        verify(queue).produceTask(eq(NotifyOperatorsMonitoringAlertProcessor.class), payload.capture());
        equal("Сравнить идентификатор задачи с ожидаемым результатом", 11L, payload.getValue().getMonitoringAlertId());
        equal("Сравнить публичный ответ с ожидаемым результатом", mapped, result);
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> sourceSystems() {
        return java.util.stream.Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(null, "EXTERNAL_MONITORING_V1"),
                org.junit.jupiter.params.provider.Arguments.of(" ", "EXTERNAL_MONITORING_V1"),
                org.junit.jupiter.params.provider.Arguments.of("  EXTERNAL_V2  ", "EXTERNAL_V2"));
    }

    @Test
    @DisplayName("Повторное событие отклоняется без сохранения и уведомлений")
    void rejectsDuplicate() {
        // Подготовка повторного внешнего идентификатора.
        when(alerts.existsByExternalEventId("ext-42")).thenReturn(true);
        var request = new IngestMonitoringEventRequest().externalEventId(" ext-42 ");
        // Действие.
        var error = Allure.step("Принять повторное событие", () -> assertThrows(BaseException.class, () -> service.ingest(request)));
        // Проверка конфликта и отсутствия побочных эффектов.
        equal("Сравнить код конфликта с ожидаемым результатом", 409, error.getCode());
        verify(alerts, never()).save(any());
        verifyNoInteractions(time, mapper, incidents, json, queue);
    }

    @Test
    @DisplayName("Список использует фильтр статуса, чтение одного события проверяет существование")
    void listsAndReadsAlerts() {
        // Подготовка общей и отфильтрованной страниц.
        Page<MonitoringAlertEntity> page = new PageImpl<>(List.of(MonitoringAlertEntity.builder().id(11L).build()));
        when(mapper.toModelStatus(MonitoringAlertStatusApi.NEW)).thenReturn(MonitoringAlertStatus.NEW);
        when(alerts.findByStatusOrderByReceivedAtDesc(MonitoringAlertStatus.NEW, PageRequest.of(0, 5))).thenReturn(page);
        when(alerts.findAllByOrderByReceivedAtDesc(PageRequest.of(1, 5))).thenReturn(page);
        var list = new MonitoringAlertListResponse();
        when(mapper.toListResponse(page)).thenReturn(list);
        var entity = page.getContent().get(0);
        when(alerts.findById(11L)).thenReturn(Optional.of(entity));
        var item = new MonitoringAlertResponse().id(11L);
        when(mapper.toResponse(entity)).thenReturn(item);
        // Действие.
        var filtered = Allure.step("Получить новые события", () -> service.list(MonitoringAlertStatusApi.NEW, 0, 5));
        var all = Allure.step("Получить все события", () -> service.list(null, 1, 5));
        var found = Allure.step("Получить событие по идентификатору", () -> service.getById(11L));
        var error = Allure.step("Получить отсутствующее событие", () -> assertThrows(BaseException.class, () -> service.getById(99L)));
        // Проверка результатов чтения.
        equal("Сравнить отфильтрованную страницу с ожидаемым результатом", list, filtered);
        equal("Сравнить общую страницу с ожидаемым результатом", list, all);
        equal("Сравнить найденное событие с ожидаемым результатом", item, found);
        equal("Сравнить причину отсутствия события с ожидаемым результатом", "monitoring_alert.not_found", error.getMessage());
    }
}
