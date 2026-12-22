package gov.mib.aims.e2e;

import gov.mib.aims.e2e.AnalyticsBusinessFixtures.Custody;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.AnalyticsDashboardPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Аналитика")
@Story("Просмотр аналитики по тюремному заключению")
@DisplayName("UC23. Просмотр аналитики по тюремному заключению")
@Import(AnalyticsBusinessFixtures.class)
class DetentionTermAnalyticsE2ETest extends BaseE2ETest {
    @Autowired
    private AnalyticsBusinessFixtures analyticsFixtures;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Руководитель просматривает статус и назначенный срок заключения по инциденту")
    @Description("Руководитель просматривает статусы и сроки заключения по выбранному инциденту.")
    void shouldFilterCustodyAndAssignedTermByIncident(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.5.3");
        // Подготовка единственной заявки на семь суток под стражей у собственного инцидента.
        startBrowser(browser);
        Account management = fixtures.account("management", "admin");
        Custody custody = analyticsFixtures.custody(fixtures.account("operator", "operator"), fixtures.alien("Слизень").getId());
        snapshot("Исходное заключение", custody);
        new LoginPage(driver, baseUrl()).authenticate(management);
        Allure.step("Выполнен вход под руководителем (management)");

        // Действия: выбрать заключение и ограничить данные номером инцидента.
        AnalyticsDashboardPage analytics = new AnalyticsDashboardPage(driver);
        uiStep("Перейти на вкладку «Аналитика»", analytics::open);
        equal("Первым открыт раздел инцидентов", "Инциденты", analytics.selectedDashboard());
        uiStep("Выбрать раздел «Заключение»", () -> analytics.selectDashboard("detentions"));
        equal("Блок по статусам отображается", true, analytics.hasWidget("По статусам"));
        equal("Блок назначенного срока отображается", true, analytics.hasWidget("Назначенный срок"));
        uiStep("Ввести номер инцидента с единственной заявкой на семь суток", () -> analytics.filterIncident(custody.incidentId()));

        // Проверки распределений выбранного исторического среза.
        equal("Под стражей по статусам", 1, analytics.group("По статусам", "IN_CUSTODY"));
        equal("Назначенный срок до 30 суток", 1, analytics.group("Назначенный срок", "UP_TO_30"));
        equal("Сводное количество под стражей", 1, analytics.count("Под стражей"));
    }
}
