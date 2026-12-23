package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.data.SecurityTestData.AnalyticsPeriod;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;

import java.util.List;

import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;

public class EquipmentStatisticsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                statistic("Число полученных единиц оборудования", "/api/v1/equipment/statistics/received-count"),
                statistic("Число выданных единиц оборудования", "/api/v1/equipment/statistics/issued-count"),
                statistic("Число возвращённых единиц оборудования", "/api/v1/equipment/statistics/returned-count"),
                statistic("Общее число на конец периода", "/api/v1/equipment/statistics/total-at-to"),
                statistic("Доступное оборудование на конец периода", "/api/v1/equipment/statistics/available-at-to"),
                statistic("Выданное оборудование на конец периода", "/api/v1/equipment/statistics/issued-at-to"),
                statistic("Динамика за период", "/api/v1/equipment/statistics/trend"),
                statistic("Оборудование по типам", "/api/v1/equipment/statistics/inventory-by-type"),
                statistic("Открытые заявки на оборудование", "/api/v1/equipment/statistics/open-requests"),
                statistic("Ожидаемые поставки по типам", "/api/v1/equipment/statistics/expected-deliveries-by-type"),
                statistic("Невозвращённое оборудование по инцидентам", "/api/v1/equipment/statistics/outstanding-by-incident"));
    }

    private static SecurityScenario<AnalyticsPeriod> statistic(String name, String path) {
        return SecurityScenario.<AnalyticsPeriod>named("Аналитика оборудования: " + name)
                .feature("Аналитика оборудования")
                .endpoint(GET, path)
                .prepareData(SecurityTestData::analyticsPeriod)
                .request((period, request) -> request
                        .queryParam("from", period.from())
                        .queryParam("to", period.to()))
                .expectStatus(200, ADMIN, MANAGEMENT)
                .expectStatus(403, OPERATOR, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, PRISON_GUARD, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .build();
    }
}
