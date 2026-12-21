package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.MonitoringAlertEntity;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.MonitoringAlertResponse;
import gov.mib.aims.backend.generated.model.MonitoringAlertStatusApi;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.MonitoringAlertStatus;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.when;

@Feature("Работа с мониторингом")
@DisplayName("Тестирование класса MonitoringAlertMapper")
class MonitoringAlertMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private static final LocalDateTime LOCAL = UTC.toLocalDateTime();
    @Mock private ChronoService chronoService;
    @Mock private IncidentMapper incidentMapper;
    @InjectMocks private MonitoringAlertMapper mapper;

    @Test
    @DisplayName("Алерт мониторинга сохраняет реквизиты и независимые ссылки на медиа")
    void responseAndPage() {
        // Подготовка алерта и смежных преобразований.
        var receivedAt = LOCAL.plusMinutes(5);
        var createdAt = LOCAL.plusMinutes(10);
        var entity = MonitoringAlertEntity.builder().id(7L).externalEventId("event-1").sourceSystem("radar")
                .status(MonitoringAlertStatus.INCIDENT_CREATED).eventType(IncidentEventType.CONTACT_SUSPECT)
                .location("Москва").description("Контакт").detectedAt(LOCAL).receivedAt(receivedAt).createdAt(createdAt)
                .mediaUrls(new ArrayList<>(List.of("https://example.test/photo"))).incidentId(42L).build();
        when(chronoService.toOffsetDateTime(LOCAL)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(receivedAt)).thenReturn(UTC.plusMinutes(5));
        when(chronoService.toOffsetDateTime(createdAt)).thenReturn(UTC.plusMinutes(10));
        when(incidentMapper.toApiEventType(IncidentEventType.CONTACT_SUSPECT)).thenReturn(IncidentEventTypeApi.CONTACT_SUSPECT);
        // Действие.
        var actual = Allure.step("Преобразовать страницу алертов", () -> mapper.toListResponse(
                new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5)));
        // Проверка полей и независимости ссылок.
        equal("Сравнить с ожидаемым значением: алерт", new MonitoringAlertResponse().id(7L).externalEventId("event-1").sourceSystem("radar")
                .status(MonitoringAlertStatusApi.INCIDENT_CREATED).eventType(IncidentEventTypeApi.CONTACT_SUSPECT)
                .location("Москва").description("Контакт").detectedAt(UTC)
                .receivedAt(UTC.plusMinutes(5)).createdAt(UTC.plusMinutes(10))
                .mediaUrls(List.of("https://example.test/photo")).incidentId(42L), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
        entity.getMediaUrls().clear();
        equal("Сравнить с ожидаемым значением: медиа независимы от сущности", List.of("https://example.test/photo"), actual.getItems().get(0).getMediaUrls());
    }

    @Test
    @DisplayName("Отсутствующие медиа становятся пустым списком, статусы преобразуются в обе стороны")
    void missingMediaAndStatuses() {
        // Подготовка алерта без медиа.
        var entity = MonitoringAlertEntity.builder().status(MonitoringAlertStatus.NEW).mediaUrls(null).build();
        // Действие.
        var actual = Allure.step("Преобразовать алерт без медиа", () -> mapper.toResponse(entity));
        // Проверка пустого списка, статуса и допуска отсутствующего фильтра.
        equal("Сравнить с ожидаемым значением: медиа", List.of(), actual.getMediaUrls());
        equal("Сравнить с ожидаемым значением: новый алерт", MonitoringAlertStatusApi.NEW, actual.getStatus());
        equal("Сравнить с ожидаемым значением: отсутствующий фильтр", null, mapper.toModelStatus(null));
        for (var status : MonitoringAlertStatusApi.values()) {
            equal("Сравнить с ожидаемым значением: статус " + status, MonitoringAlertStatus.valueOf(status.name()),
                    Allure.step("Преобразовать статус " + status, () -> mapper.toModelStatus(status)));
        }
    }
}
