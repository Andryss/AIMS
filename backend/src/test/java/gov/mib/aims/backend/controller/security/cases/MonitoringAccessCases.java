package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.IngestMonitoringEventRequest;

import java.time.OffsetDateTime;
import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class MonitoringAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                ingest(),
                list(),
                get());
    }

    private static SecurityScenario<NoData> ingest() {
        return SecurityScenario.<NoData>named("Приём события внешнего мониторинга по API-ключу")
                .feature("Внешний мониторинг")
                .endpoint(POST, "/api/v1/integration/monitoring/events")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .jsonBody(new IngestMonitoringEventRequest()
                                .externalEventId("security-new-event")
                                .sourceSystem("Security source")
                                .detectedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"))
                                .location("Security location")
                                .eventType(IncidentEventTypeApi.UNIDENTIFIED_SIGHTING)
                                .description("Security event")
                                .mediaUrls(List.of())))
                .expectStatus(201, INTEGRATION)
                .expectStatus(401, ANONYMOUS)
                .expectStatus(403, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение алертов внешнего мониторинга")
                .feature("Внешний мониторинг")
                .endpoint(GET, "/api/v1/monitoring/alerts")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<MonitoringAlert> get() {
        return SecurityScenario.<MonitoringAlert>named("Получение алерта внешнего мониторинга")
                .feature("Внешний мониторинг")
                .endpoint(GET, "/api/v1/monitoring/alerts/{id}")
                .prepareData(SecurityTestData::createMonitoringAlert)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }
}
