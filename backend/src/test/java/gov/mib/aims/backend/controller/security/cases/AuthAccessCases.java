package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.SignInRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class AuthAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                signIn(),
                currentUser());
    }

    private static SecurityScenario<NoData> signIn() {
        return SecurityScenario.<NoData>named("Вход с корректными учётными данными")
                .feature("Управление пользователями")
                .endpoint(POST, "/api/v1/auth/signin")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .jsonBody(new SignInRequest()
                                .login("operator")
                                .password("operator")))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER, ANONYMOUS, INTEGRATION)
                .build();
    }

    private static SecurityScenario<NoData> currentUser() {
        return SecurityScenario.<NoData>named("Получение текущего пользователя")
                .feature("Управление пользователями")
                .endpoint(GET, "/api/v1/auth/me")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }
}
