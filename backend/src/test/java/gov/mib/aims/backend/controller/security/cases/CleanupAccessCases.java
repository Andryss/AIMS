package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeCleanupStatusRequest;
import gov.mib.aims.backend.generated.model.CleanupStatusApi;
import gov.mib.aims.backend.generated.model.CreateCleanupReportRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class CleanupAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                getReport(),
                createReport(),
                startCleanup());
    }

    private static SecurityScenario<Incident> getReport() {
        return SecurityScenario.<Incident>named("Получение отчёта об очистке")
                .feature("Очистка и прикрытие")
                .endpoint(GET, "/api/v1/incidents/{id}/cleanup-report")
                .prepareData(SecurityTestData::createIncidentWithCleanupReport)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<Incident> createReport() {
        return SecurityScenario.<Incident>named("Создание отчёта об очистке")
                .feature("Очистка и прикрытие")
                .endpoint(POST, "/api/v1/incidents/{id}/cleanup-report")
                .prepareData(SecurityTestData::createExecutingIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new CreateCleanupReportRequest()
                                .description("Security cleanup")
                                .attachmentFileIds(List.of(data.attachmentId()))))
                .expectStatus(201, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<Incident> startCleanup() {
        return SecurityScenario.<Incident>named("Начало очистки инцидента")
                .feature("Очистка и прикрытие")
                .endpoint(POST, "/api/v1/incidents/{id}/cleanup-status")
                .prepareData(SecurityTestData::createExecutingIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeCleanupStatusRequest()
                                .status(CleanupStatusApi.PREPARATION)))
                .expectStatus(200, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }
}
