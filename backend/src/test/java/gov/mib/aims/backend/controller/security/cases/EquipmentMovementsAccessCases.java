package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeEquipmentMovementStatusRequest;
import gov.mib.aims.backend.generated.model.EquipmentMovementOperationApi;
import gov.mib.aims.backend.generated.model.EquipmentMovementStatusApi;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.generated.model.SaveEquipmentMovementRequest;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class EquipmentMovementsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                create(),
                get(),
                update(),
                history(),
                process(),
                updateOwnAnalyst(),
                updateOwnAgent(),
                cancelOwnOperator(),
                cancelOwnAnalyst(),
                cancelOwnAgent());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка заявок на оборудование")
                .feature("Движение оборудования")
                .endpoint(GET, "/api/v1/equipment-movements")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, TENDER_MANAGER, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Incident> create() {
        return SecurityScenario.<Incident>named("Создание заявки на выдачу оборудования")
                .feature("Движение оборудования")
                .endpoint(POST, "/api/v1/equipment-movements")
                .prepareData(SecurityTestData::createExecutingIncident)
                .request((data, request) -> request
                        .jsonBody(new SaveEquipmentMovementRequest()
                                .operation(EquipmentMovementOperationApi.ISSUE)
                                .incidentId(data.id())
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(1)))
                .expectStatus(201, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> get() {
        return SecurityScenario.<Movement>named("Получение заявки на оборудование")
                .feature("Движение оборудования")
                .endpoint(GET, "/api/v1/equipment-movements/{id}")
                .prepareData(SecurityTestData::createPendingMovementByOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, TENDER_MANAGER, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> update() {
        return SecurityScenario.<Movement>named("Редактирование заявки OPERATOR на оборудование")
                .feature("Движение оборудования")
                .endpoint(PUT, "/api/v1/equipment-movements/{id}")
                .prepareData(SecurityTestData::createPendingMovementByOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveEquipmentMovementRequest()
                                .operation(EquipmentMovementOperationApi.ISSUE)
                                .incidentId(data.incidentId())
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(2)))
                .expectStatus(200, OPERATOR, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> history() {
        return SecurityScenario.<Movement>named("Получение истории заявки на оборудование")
                .feature("Движение оборудования")
                .endpoint(GET, "/api/v1/equipment-movements/{id}/history")
                .prepareData(SecurityTestData::createPendingMovementByOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, TENDER_MANAGER, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> process() {
        return SecurityScenario.<Movement>named("Взятие заявки на оборудование в обработку")
                .feature("Движение оборудования")
                .endpoint(PATCH, "/api/v1/equipment-movements/{id}/status")
                .prepareData(SecurityTestData::createPendingMovementByOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeEquipmentMovementStatusRequest()
                                .status(EquipmentMovementStatusApi.PROCESSING)))
                .expectStatus(200, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> updateOwnAnalyst() {
        return SecurityScenario.<Movement>named("Редактирование собственной заявки ANALYST")
                .feature("Движение оборудования")
                .endpoint(PUT, "/api/v1/equipment-movements/{id}")
                .prepareData(SecurityTestData::createPendingMovementByAnalyst)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveEquipmentMovementRequest()
                                .operation(EquipmentMovementOperationApi.ISSUE)
                                .incidentId(data.incidentId())
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(2)))
                .expectStatus(200, ANALYST, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> updateOwnAgent() {
        return SecurityScenario.<Movement>named("Редактирование собственной заявки AGENT")
                .feature("Движение оборудования")
                .endpoint(PUT, "/api/v1/equipment-movements/{id}")
                .prepareData(SecurityTestData::createPendingMovementByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveEquipmentMovementRequest()
                                .operation(EquipmentMovementOperationApi.ISSUE)
                                .incidentId(data.incidentId())
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(2)))
                .expectStatus(200, ADMIN, AGENT, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> cancelOwnOperator() {
        return SecurityScenario.<Movement>named("Отмена собственной заявки на оборудование OPERATOR")
                .feature("Движение оборудования")
                .endpoint(PATCH, "/api/v1/equipment-movements/{id}/status")
                .prepareData(SecurityTestData::createPendingMovementByOperator)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeEquipmentMovementStatusRequest()
                                .status(EquipmentMovementStatusApi.CANCELLED)
                                .comment("Отмена автором")))
                .expectStatus(200, OPERATOR, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> cancelOwnAnalyst() {
        return SecurityScenario.<Movement>named("Отмена собственной заявки на оборудование ANALYST")
                .feature("Движение оборудования")
                .endpoint(PATCH, "/api/v1/equipment-movements/{id}/status")
                .prepareData(SecurityTestData::createPendingMovementByAnalyst)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeEquipmentMovementStatusRequest()
                                .status(EquipmentMovementStatusApi.CANCELLED)
                                .comment("Отмена автором")))
                .expectStatus(200, ANALYST, ADMIN, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Movement> cancelOwnAgent() {
        return SecurityScenario.<Movement>named("Отмена собственной заявки на оборудование AGENT")
                .feature("Движение оборудования")
                .endpoint(PATCH, "/api/v1/equipment-movements/{id}/status")
                .prepareData(SecurityTestData::createPendingMovementByAgent)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeEquipmentMovementStatusRequest()
                                .status(EquipmentMovementStatusApi.CANCELLED)
                                .comment("Отмена автором")))
                .expectStatus(200, ADMIN, AGENT, STOREKEEPER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }
}
