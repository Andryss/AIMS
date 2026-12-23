package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeIncidentStatusRequest;
import gov.mib.aims.backend.generated.model.CreateIncidentCommentRequest;
import gov.mib.aims.backend.generated.model.CreateIncidentRequest;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.IncidentStatusApi;
import gov.mib.aims.backend.generated.model.LinkIncidentAlienRequest;
import gov.mib.aims.backend.generated.model.SetIncidentExecutorsRequest;
import gov.mib.aims.backend.generated.model.SetIncidentResponsibleRequest;
import gov.mib.aims.backend.generated.model.SetIncidentThreatLevelRequest;
import gov.mib.aims.backend.generated.model.UpdateIncidentRequest;

import java.time.OffsetDateTime;
import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class IncidentsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                create(),
                get(),
                update(),
                sendToAnalysis(),
                classifyAlien(),
                linkAlien(),
                listComments(),
                createComment(),
                history(),
                calculateThreat(),
                setThreat(),
                setResponsible(),
                setExecutors(),
                approveAnalysis(),
                prepareExecution());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка инцидентов")
                .feature("Работа с инцидентами")
                .endpoint(GET, "/api/v1/incidents")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<StoredFile> create() {
        return SecurityScenario.<StoredFile>named("Создание инцидента с вложением")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents")
                .prepareData(SecurityTestData::createStoredFile)
                .request((data, request) -> request
                        .jsonBody(new CreateIncidentRequest()
                                .eventType(IncidentEventTypeApi.UNIDENTIFIED_SIGHTING)
                                .location("Security location")
                                .detectedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"))
                                .description("Security incident")
                                .attachmentFileIds(List.of(data.id()))))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> get() {
        return SecurityScenario.<Incident>named("Получение инцидента")
                .feature("Работа с инцидентами")
                .endpoint(GET, "/api/v1/incidents/{id}")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<Incident> update() {
        return SecurityScenario.<Incident>named("Изменение инцидента в статусе DRAFT")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new UpdateIncidentRequest()
                                .eventType(IncidentEventTypeApi.UNIDENTIFIED_SIGHTING)
                                .location("Updated security location")
                                .detectedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"))
                                .description("Updated incident")
                                .additionalAttachmentFileIds(List.of())))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> sendToAnalysis() {
        return SecurityScenario.<Incident>named("Передача инцидента DRAFT на анализ")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/status")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeIncidentStatusRequest()
                                .status(IncidentStatusApi.READY_FOR_ANALYSIS)
                                .comment("Передача на анализ")))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> classifyAlien() {
        return SecurityScenario.<Incident>named("Распознавание инопланетянина по вложению")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/alien-classification")
                .prepareData(SecurityTestData::createAnalysisIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> linkAlien() {
        return SecurityScenario.<Incident>named("Связывание инцидента с инопланетянином")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}/alien")
                .prepareData(SecurityTestData::createAnalysisIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new LinkIncidentAlienRequest()
                                .alienId(data.alienId())))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> listComments() {
        return SecurityScenario.<Incident>named("Получение комментариев инцидента")
                .feature("Работа с инцидентами")
                .endpoint(GET, "/api/v1/incidents/{id}/comments")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<Incident> createComment() {
        return SecurityScenario.<Incident>named("Добавление комментария к инциденту")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/comments")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new CreateIncidentCommentRequest()
                                .text("Security comment")))
                .expectStatus(201, OPERATOR, ANALYST, ADMIN, AGENT, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<Incident> history() {
        return SecurityScenario.<Incident>named("Получение истории инцидента")
                .feature("Работа с инцидентами")
                .endpoint(GET, "/api/v1/incidents/{id}/history")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<Incident> calculateThreat() {
        return SecurityScenario.<Incident>named("Расчёт уровня угрозы инцидента")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/threat-calculation")
                .prepareData(SecurityTestData::createAnalysisIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> setThreat() {
        return SecurityScenario.<Incident>named("Установка уровня угрозы инцидента")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}/threat-level")
                .prepareData(SecurityTestData::createAnalysisIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SetIncidentThreatLevelRequest()
                                .threatLevel(3)))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> setResponsible() {
        return SecurityScenario.<Incident>named("Назначение ответственного агента")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}/responsible")
                .prepareData(SecurityTestData::createAssignableIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SetIncidentResponsibleRequest()
                                .userId(data.agentId())))
                .expectStatus(200, ADMIN, AGENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> setExecutors() {
        return SecurityScenario.<Incident>named("Назначение исполнителей инцидента")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}/executors")
                .prepareData(SecurityTestData::createAssignableIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SetIncidentExecutorsRequest()
                                .userIds(List.of(data.agentId()))))
                .expectStatus(200, ADMIN, AGENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> approveAnalysis() {
        return SecurityScenario.<Incident>named("Завершение анализа инцидента")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/status")
                .prepareData(SecurityTestData::createAnalysisIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeIncidentStatusRequest()
                                .status(IncidentStatusApi.READY_FOR_EXECUTION)
                                .comment("Анализ завершён")))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> prepareExecution() {
        return SecurityScenario.<Incident>named("Начало подготовки инцидента к выполнению")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/status")
                .prepareData(SecurityTestData::createAssignableIncident)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeIncidentStatusRequest()
                                .status(IncidentStatusApi.PREPARATION_FOR_EXECUTION)
                                .comment("Начало подготовки")))
                .expectStatus(200, ADMIN, AGENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }
}
