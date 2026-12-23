package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeDetentionRequestStatusRequest;
import gov.mib.aims.backend.generated.model.DetentionRequestStatusApi;
import gov.mib.aims.backend.generated.model.SaveDetentionRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class DetentionRequestsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                create(),
                get(),
                update(),
                accept(),
                history(),
                cancelOwnDetention());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка заявок на заключение")
                .feature("Заявки на заключение")
                .endpoint(GET, "/api/v1/detention-requests")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> create() {
        return SecurityScenario.<Incident>named("Создание заявки на заключение")
                .feature("Заявки на заключение")
                .endpoint(POST, "/api/v1/detention-requests")
                .prepareData(SecurityTestData::createExecutingIncident)
                .request((data, request) -> request
                        .jsonBody(new SaveDetentionRequest()
                                .incidentId(data.id())
                                .subjectName("Security subject")
                                .subjectDescription("Security description")
                                .durationDays(7)))
                .expectStatus(201, ADMIN, AGENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Detention> get() {
        return SecurityScenario.<Detention>named("Получение заявки на заключение")
                .feature("Заявки на заключение")
                .endpoint(GET, "/api/v1/detention-requests/{id}")
                .prepareData(SecurityTestData::createNewDetentionByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, CLEANER)
                .build();
    }

    private static SecurityScenario<Detention> update() {
        return SecurityScenario.<Detention>named("Редактирование заявки AGENT на заключение")
                .feature("Заявки на заключение")
                .endpoint(PUT, "/api/v1/detention-requests/{id}")
                .prepareData(SecurityTestData::createNewDetentionByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveDetentionRequest()
                                .incidentId(data.incidentId())
                                .subjectName("Updated security subject")
                                .subjectDescription("Updated description")
                                .durationDays(7)))
                .expectStatus(200, ADMIN, AGENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER)
                .build();
    }

    private static SecurityScenario<Detention> accept() {
        return SecurityScenario.<Detention>named("Принятие заявки на заключение")
                .feature("Заявки на заключение")
                .endpoint(PATCH, "/api/v1/detention-requests/{id}/status")
                .prepareData(SecurityTestData::createNewDetentionByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeDetentionRequestStatusRequest()
                                .status(DetentionRequestStatusApi.ACCEPTED)))
                .expectStatus(200, ADMIN, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER)
                .build();
    }

    private static SecurityScenario<Detention> history() {
        return SecurityScenario.<Detention>named("Получение истории заявки на заключение")
                .feature("Заявки на заключение")
                .endpoint(GET, "/api/v1/detention-requests/{id}/history")
                .prepareData(SecurityTestData::createNewDetentionByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, CLEANER)
                .build();
    }

    private static SecurityScenario<Detention> cancelOwnDetention() {
        return SecurityScenario.<Detention>named("Отмена собственной заявки AGENT на заключение")
                .feature("Заявки на заключение")
                .endpoint(PATCH, "/api/v1/detention-requests/{id}/status")
                .prepareData(SecurityTestData::createNewDetentionByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeDetentionRequestStatusRequest()
                                .status(DetentionRequestStatusApi.CANCELLED)
                                .comment("Отмена заявки автором")))
                .expectStatus(200, ADMIN, AGENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER)
                .build();
    }
}
