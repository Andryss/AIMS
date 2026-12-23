package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.generated.model.SaveEquipmentRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class EquipmentAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                create(),
                get(),
                update(),
                history());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка оборудования")
                .feature("Работа с оборудованием")
                .endpoint(GET, "/api/v1/equipment")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<NoData> create() {
        return SecurityScenario.<NoData>named("Регистрация оборудования")
                .feature("Работа с оборудованием")
                .endpoint(POST, "/api/v1/equipment")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .jsonBody(new SaveEquipmentRequest()
                                .type(EquipmentTypeApi.NEURALYZER)
                                .model("Security model")
                                .serialNumber("SECURITY-NEW")))
                .expectStatus(201, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Equipment> get() {
        return SecurityScenario.<Equipment>named("Получение карточки оборудования")
                .feature("Работа с оборудованием")
                .endpoint(GET, "/api/v1/equipment/{id}")
                .prepareData(SecurityTestData::createEquipment)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Equipment> update() {
        return SecurityScenario.<Equipment>named("Изменение карточки оборудования")
                .feature("Работа с оборудованием")
                .endpoint(PUT, "/api/v1/equipment/{id}")
                .prepareData(SecurityTestData::createEquipment)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveEquipmentRequest()
                                .type(EquipmentTypeApi.NEURALYZER)
                                .model("Security model")
                                .serialNumber("SECURITY-NEW")))
                .expectStatus(200, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Equipment> history() {
        return SecurityScenario.<Equipment>named("Получение истории оборудования")
                .feature("Работа с оборудованием")
                .endpoint(GET, "/api/v1/equipment/{id}/history")
                .prepareData(SecurityTestData::createEquipment)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, PRISON_GUARD, CLEANER)
                .build();
    }
}
