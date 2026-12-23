package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.ChangeTenderStatusRequest;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.generated.model.ReceiveTenderEquipmentRequest;
import gov.mib.aims.backend.generated.model.ReceiveTenderRequest;
import gov.mib.aims.backend.generated.model.SaveTenderParticipantRequest;
import gov.mib.aims.backend.generated.model.SaveTenderRequest;
import gov.mib.aims.backend.generated.model.SelectTenderWinnerRequest;
import gov.mib.aims.backend.generated.model.TenderStatusApi;

import java.util.List;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

public class TendersAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                list(),
                create(),
                get(),
                update(),
                startCollection(),
                participants(),
                createParticipant(),
                updateParticipant(),
                winner(),
                receive(),
                history(),
                cancelOwnNeed());
    }

    private static SecurityScenario<NoData> list() {
        return SecurityScenario.<NoData>named("Получение списка тендеров")
                .feature("Закупка оборудования")
                .endpoint(GET, "/api/v1/tenders")
                .prepareData(SecurityTestData::noDataRequired)
                .request((unused, request) -> {
                })
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<NoData> create() {
        return SecurityScenario.<NoData>named("Создание потребности в закупке")
                .feature("Закупка оборудования")
                .endpoint(POST, "/api/v1/tenders")
                .prepareData(SecurityTestData::noDataRequired)
                .request((data, request) -> request
                        .jsonBody(new SaveTenderRequest()
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(1)
                                .conditions("Security conditions")))
                .expectStatus(201, ADMIN, STOREKEEPER, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> get() {
        return SecurityScenario.<Tender>named("Получение карточки тендера")
                .feature("Закупка оборудования")
                .endpoint(GET, "/api/v1/tenders/{id}")
                .prepareData(SecurityTestData::createTenderNeedByStorekeeper)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> update() {
        return SecurityScenario.<Tender>named("Редактирование потребности STOREKEEPER")
                .feature("Закупка оборудования")
                .endpoint(PUT, "/api/v1/tenders/{id}")
                .prepareData(SecurityTestData::createTenderNeedByStorekeeper)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveTenderRequest()
                                .equipmentType(EquipmentTypeApi.NEURALYZER)
                                .quantity(1)
                                .conditions("Security conditions")))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> startCollection() {
        return SecurityScenario.<Tender>named("Открытие сбора предложений по тендеру")
                .feature("Закупка оборудования")
                .endpoint(PATCH, "/api/v1/tenders/{id}/status")
                .prepareData(SecurityTestData::createTenderNeedByStorekeeper)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeTenderStatusRequest()
                                .status(TenderStatusApi.COLLECTING_OFFERS)))
                .expectStatus(200, ADMIN, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> participants() {
        return SecurityScenario.<Tender>named("Получение участников тендера")
                .feature("Закупка оборудования")
                .endpoint(GET, "/api/v1/tenders/{id}/participants")
                .prepareData(SecurityTestData::createTenderWithParticipant)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> createParticipant() {
        return SecurityScenario.<Tender>named("Добавление участника тендера")
                .feature("Закупка оборудования")
                .endpoint(POST, "/api/v1/tenders/{id}/participants")
                .prepareData(SecurityTestData::createTenderCollectingOffers)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SaveTenderParticipantRequest()
                                .name("Security supplier")
                                .proposal("Security proposal")))
                .expectStatus(201, ADMIN, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> updateParticipant() {
        return SecurityScenario.<Tender>named("Изменение предложения участника тендера")
                .feature("Закупка оборудования")
                .endpoint(PUT, "/api/v1/tenders/{id}/participants/{participantId}")
                .prepareData(SecurityTestData::createTenderWithParticipant)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .pathParam("participantId", data.participantId())
                        .jsonBody(new SaveTenderParticipantRequest()
                                .name("Security supplier")
                                .proposal("Security proposal")))
                .expectStatus(200, ADMIN, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> winner() {
        return SecurityScenario.<Tender>named("Выбор победителя тендера")
                .feature("Закупка оборудования")
                .endpoint(POST, "/api/v1/tenders/{id}/winner")
                .prepareData(SecurityTestData::createTenderWithParticipant)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new SelectTenderWinnerRequest()
                                .participantId(data.participantId())))
                .expectStatus(200, ADMIN, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> receive() {
        return SecurityScenario.<Tender>named("Приёмка поставки по тендеру")
                .feature("Закупка оборудования")
                .endpoint(POST, "/api/v1/tenders/{id}/receipt")
                .prepareData(SecurityTestData::createTenderAwaitingDelivery)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ReceiveTenderRequest()
                                .equipment(List.of(new ReceiveTenderEquipmentRequest()
                                .model("Security delivered")
                                .serialNumber("SECURITY-DELIVERED")))))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> history() {
        return SecurityScenario.<Tender>named("Получение истории тендера")
                .feature("Закупка оборудования")
                .endpoint(GET, "/api/v1/tenders/{id}/history")
                .prepareData(SecurityTestData::createTenderNeedByStorekeeper)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, PRISON_GUARD, CLEANER)
                .build();
    }

    private static SecurityScenario<Tender> cancelOwnNeed() {
        return SecurityScenario.<Tender>named("Отмена собственной потребности STOREKEEPER")
                .feature("Закупка оборудования")
                .endpoint(PATCH, "/api/v1/tenders/{id}/status")
                .prepareData(SecurityTestData::createTenderNeedByStorekeeper)
                .request((data, request) -> request
                        .pathParam("id", data.id())
                        .jsonBody(new ChangeTenderStatusRequest()
                                .status(TenderStatusApi.CANCELLED)
                                .comment("Отмена потребности автором")))
                .expectStatus(200, ADMIN, STOREKEEPER, TENDER_MANAGER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER)
                .build();
    }
}
