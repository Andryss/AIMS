package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.BatchUsersRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class UsersAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                search(),
                batch());
    }

    private static SecurityScenario<NoData> search() {
        return SecurityScenario.<NoData>named("Поиск пользователей")
                .feature("Управление пользователями")
                .endpoint(GET, "/api/v1/users/search")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .queryParam("q", "operator")
                        .queryParam("page", 0)
                        .queryParam("size", 5))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<Long> batch() {
        return SecurityScenario.<Long>named("Получение пользователей по идентификаторам")
                .feature("Управление пользователями")
                .endpoint(POST, "/api/v1/users/batch")
                .prepareData(SecurityTestData::findOperatorId)
                .request((data, request) -> request
                        .jsonBody(new BatchUsersRequest()
                                .ids(List.of(data))))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }
}
