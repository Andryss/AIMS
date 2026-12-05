package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeIncidentStatusRequest;
import gov.mib.aims.backend.generated.model.CreateIncidentRequest;
import gov.mib.aims.backend.generated.model.SignInRequest;
import gov.mib.aims.backend.generated.model.UpdateIncidentRequest;
import org.springframework.core.io.Resource;

import java.time.OffsetDateTime;
import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static gov.mib.aims.backend.generated.model.IncidentEventTypeApi.UNIDENTIFIED_SIGHTING;
import static gov.mib.aims.backend.generated.model.IncidentStatusApi.READY_FOR_ANALYSIS;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

/** Сценарии HTTP-запросов и явные ожидания доступа по ролям. */
public class SecurityAccessCases {
    private SecurityAccessCases() {
    }

    public static List<SecurityScenario<?>> cases() {
        return List.of(signIn(), createIncident(), updateIncident(), sendIncidentToAnalysis(), uploadFile());
    }

    private static SecurityScenario<NoData> signIn() {
        return SecurityScenario.<NoData>named("Вход с корректными учётными данными")
                .feature("Управление пользователями")
                .endpoint(POST, "/api/v1/auth/signin")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> request.jsonBody(new SignInRequest()
                        .login("operator")
                        .password("operator")))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER,
                        TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER, ANONYMOUS)
                .build();
    }

    private static SecurityScenario<StoredFile> createIncident() {
        return SecurityScenario.<StoredFile>named("Создание инцидента с вложением")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents")
                .prepareData(SecurityTestData::createStoredFile)
                .request((attachment, request) -> request.jsonBody(new CreateIncidentRequest()
                        .eventType(UNIDENTIFIED_SIGHTING)
                        .location("Security location")
                        .detectedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"))
                        .description("Security incident")
                        .attachmentFileIds(List.of(attachment.id()))))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER,
                        MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS)
                .build();
    }

    private static SecurityScenario<Incident> updateIncident() {
        return SecurityScenario.<Incident>named("Изменение инцидента в статусе DRAFT")
                .feature("Работа с инцидентами")
                .endpoint(PUT, "/api/v1/incidents/{id}")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((incident, request) -> request
                        .pathParam("id", incident.id())
                        .jsonBody(new UpdateIncidentRequest()
                                .eventType(UNIDENTIFIED_SIGHTING)
                                .location("Updated security location")
                                .detectedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"))
                                .description("Updated incident")
                                .additionalAttachmentFileIds(List.of())))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER,
                        MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS)
                .build();
    }

    private static SecurityScenario<Incident> sendIncidentToAnalysis() {
        return SecurityScenario.<Incident>named("Передача инцидента DRAFT на анализ")
                .feature("Работа с инцидентами")
                .endpoint(POST, "/api/v1/incidents/{id}/status")
                .prepareData(SecurityTestData::createDraftIncident)
                .request((incident, request) -> request
                        .pathParam("id", incident.id())
                        .jsonBody(new ChangeIncidentStatusRequest()
                                .status(READY_FOR_ANALYSIS)
                                .comment("Передача на анализ")))
                .expectStatus(200, OPERATOR, ADMIN)
                .expectStatus(403, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER,
                        MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS)
                .build();
    }

    private static SecurityScenario<Resource> uploadFile() {
        return SecurityScenario.<Resource>named("Загрузка PNG-файла")
                .feature("Работа с файлами")
                .endpoint(POST, "/api/v1/files")
                .prepareData(SecurityTestData::loadUploadFile)
                .request((file, request) -> request.file("file", file))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, CLEANER)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS)
                .build();
    }
}
