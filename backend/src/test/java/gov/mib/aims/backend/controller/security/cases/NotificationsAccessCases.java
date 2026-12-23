package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;

public class NotificationsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                unreadCount(),
                markRead(),
                markReadOwnAnalyst(),
                markReadOwnAdmin(),
                markReadOwnAgent(),
                markReadOwnCleaner(),
                markReadOwnStorekeeper(),
                markReadOwnTenderManager(),
                markReadOwnManagement(),
                markReadOwnPrisonGuard());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка уведомлений")
                .feature("Уведомления")
                .endpoint(GET, "/api/v1/notifications")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<NoData> unreadCount() {
        return SecurityScenario.<NoData>named("Получение количества непрочитанных уведомлений")
                .feature("Уведомления")
                .endpoint(GET, "/api/v1/notifications/unread-count")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<Notification> markRead() {
        return SecurityScenario.<Notification>named("Прочтение уведомления пользователя OPERATOR")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnAnalyst() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления ANALYST")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForAnalyst)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ANALYST)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnAdmin() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления ADMIN")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForAdmin)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnAgent() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления AGENT")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, AGENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnCleaner() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления CLEANER")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForCleaner)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnStorekeeper() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления STOREKEEPER")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForStorekeeper)
                .request((data, request) -> request.pathParam("id", data.id()))
                .expectStatus(200, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnTenderManager() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления TENDER_MANAGER")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForTenderManager)
                .request((data, request) -> request.pathParam("id", data.id()))
                .expectStatus(200, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnManagement() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления MANAGEMENT")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForManagement)
                .request((data, request) -> request.pathParam("id", data.id()))
                .expectStatus(200, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Notification> markReadOwnPrisonGuard() {
        return SecurityScenario.<Notification>named("Прочтение собственного уведомления PRISON_GUARD")
                .feature("Уведомления")
                .endpoint(PATCH, "/api/v1/notifications/{id}/read")
                .prepareData(SecurityTestData::createNotificationForPrisonGuard)
                .request((data, request) -> request.pathParam("id", data.id()))
                .expectStatus(200, PRISON_GUARD)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(404, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER)
                .build();
    }
}
