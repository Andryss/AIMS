package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.data.SecurityTestData.AnalyticsPeriod;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;

import java.util.List;

import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;

public class DetentionStatisticsAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                statistic("Число созданных записей", "/api/v1/detention-requests/statistics/created-count"),
                statistic("Число заключённых под стражу", "/api/v1/detention-requests/statistics/admitted-count"),
                statistic("Число освобождённых", "/api/v1/detention-requests/statistics/released-count"),
                statistic("Ожидающие заключения на конец периода", "/api/v1/detention-requests/statistics/awaiting-at-to"),
                statistic("Заключённые на конец периода", "/api/v1/detention-requests/statistics/in-custody-at-to"),
                statistic("Просроченные сроки заключения", "/api/v1/detention-requests/statistics/overdue-at-to"),
                statistic("Продолжительность заключения", "/api/v1/detention-requests/statistics/custody-duration"),
                statistic("Динамика за период", "/api/v1/detention-requests/statistics/trend"),
                statistic("Распределение по статусам", "/api/v1/detention-requests/statistics/by-status"),
                statistic("Распределение по инопланетянам", "/api/v1/detention-requests/statistics/by-alien"),
                statistic("Распределение по назначенным срокам", "/api/v1/detention-requests/statistics/by-assigned-term"),
                statistic("Распределение по оставшемуся сроку", "/api/v1/detention-requests/statistics/by-remaining-time"),
                statistic("Предстоящие освобождения", "/api/v1/detention-requests/statistics/upcoming-releases"));
    }

    private static SecurityScenario<AnalyticsPeriod> statistic(String name, String path) {
        return SecurityScenario.<AnalyticsPeriod>named("Аналитика заключений: " + name)
                .feature("Аналитика заключений")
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
