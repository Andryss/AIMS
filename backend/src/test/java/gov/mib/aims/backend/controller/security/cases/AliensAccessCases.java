package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.SaveAlienRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class AliensAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                search(),
                create(),
                get(),
                update());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка инопланетян")
                .feature("База знаний об инопланетянах")
                .endpoint(GET, "/api/v1/aliens")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, ANALYST, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, STOREKEEPER, TENDER_MANAGER)
                .build();
    }

    private static SecurityScenario<NoData> search() {
        return SecurityScenario.<NoData>named("Поиск инопланетян")
                .feature("База знаний об инопланетянах")
                .endpoint(GET, "/api/v1/aliens/search")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .queryParam("q", "Security"))
                .expectStatus(200, ANALYST, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, STOREKEEPER, TENDER_MANAGER)
                .build();
    }

    private static SecurityScenario<NoData> create() {
        return SecurityScenario.<NoData>named("Создание записи об инопланетянине")
                .feature("База знаний об инопланетянах")
                .endpoint(POST, "/api/v1/aliens")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .jsonBody(new SaveAlienRequest()
                                .name("Security species")
                                .description("Security description")
                                .threatLevel(2)
                                .photoFileIds(List.of())))
                .expectStatus(201, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Alien> get() {
        return SecurityScenario.<Alien>named("Получение записи об инопланетянине")
                .feature("База знаний об инопланетянах")
                .endpoint(GET, "/api/v1/aliens/{id}")
                .prepareData(SecurityTestData::createAlien)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ANALYST, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, STOREKEEPER, TENDER_MANAGER)
                .build();
    }

    private static SecurityScenario<Alien> update() {
        return SecurityScenario.<Alien>named("Изменение записи об инопланетянине")
                .feature("База знаний об инопланетянах")
                .endpoint(PUT, "/api/v1/aliens/{id}")
                .prepareData(SecurityTestData::createAlien)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveAlienRequest()
                                .name("Security species")
                                .description("Security description")
                                .threatLevel(2)
                                .photoFileIds(List.of())))
                .expectStatus(200, ANALYST, ADMIN)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }
}
