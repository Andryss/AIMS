package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.data.SecurityTestData.AnalyticsPeriod;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;

import java.util.List;

import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;

public class IncidentStatisticsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                statistic("Число созданных записей", "/api/v1/incidents/statistics/created-count"),
                statistic("Число завершённых инцидентов", "/api/v1/incidents/statistics/completed-count"),
                statistic("Общее число на конец периода", "/api/v1/incidents/statistics/total-at-to"),
                statistic("Завершённые инциденты на конец периода", "/api/v1/incidents/statistics/completed-at-to"),
                statistic("Открытые инциденты на конец периода", "/api/v1/incidents/statistics/open-at-to"),
                statistic("Длительность выполнения инцидентов", "/api/v1/incidents/statistics/completion-duration"),
                statistic("Динамика за период", "/api/v1/incidents/statistics/trend"),
                statistic("Распределение по статусам", "/api/v1/incidents/statistics/by-status"),
                statistic("Распределение по типам событий", "/api/v1/incidents/statistics/by-event-type"),
                statistic("Распределение по уровням угрозы", "/api/v1/incidents/statistics/by-threat-level"),
                statistic("Распределение по числу пострадавших", "/api/v1/incidents/statistics/by-victim-count"),
                statistic("Распределение по инопланетянам", "/api/v1/incidents/statistics/by-alien"),
                statistic("Распределение по местам", "/api/v1/incidents/statistics/by-location"),
                statistic("Просроченные инциденты", "/api/v1/incidents/statistics/stale"));
    }

    private static SecurityScenario<AnalyticsPeriod> statistic(String name, String path) {
        return SecurityScenario.<AnalyticsPeriod>named("Аналитика инцидентов: " + name)
                .feature("Аналитика инцидентов")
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
