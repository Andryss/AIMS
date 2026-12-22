package gov.mib.aims.e2e;

import gov.mib.aims.e2e.AnalyticsBusinessFixtures.IncidentPeriod;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.AnalyticsDashboardPage;
import gov.mib.aims.e2e.pages.AnalyticsDashboardPage.TrendRow;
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

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Аналитика")
@Story("Просмотр аналитики по инцидентам")
@DisplayName("UC21. Просмотр аналитики по инцидентам")
@Import(AnalyticsBusinessFixtures.class)
class IncidentPeriodAnalyticsE2ETest extends BaseE2ETest {
    @Autowired
    private AnalyticsBusinessFixtures analyticsFixtures;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Руководитель просматривает показатели и динамику инцидентов за период")
    @Description("Руководитель просматривает показатели и динамику инцидентов за выбранный период.")
    void shouldShowCreatedAndCompletedCountsForSelectedPeriod(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.1.5");
        // Подготовка: единственный незавершённый инцидент внутри известного часового периода.
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account management = fixtures.account("management", "admin");
        IncidentPeriod prepared = analyticsFixtures.incidentPeriod(operator);
        snapshot("Исходный период и зарегистрированный инцидент", prepared);
        new LoginPage(driver, baseUrl()).authenticate(management);
        Allure.step("Выполнен вход под руководителем (management)");

        // Действия: выбрать аналитику, задать границы через поля и раскрыть значения графика.
        AnalyticsDashboardPage analytics = new AnalyticsDashboardPage(driver);
        uiStep("Перейти на вкладку «Аналитика»", analytics::open);
        equal("Открыт раздел инцидентов", "Инциденты", analytics.selectedDashboard());
        uiStep("Указать прошедший период регистрации инцидента", () -> analytics.setPeriod(prepared.from(), prepared.to(), browserZone));
        equal("Зарегистрировано за период", 1, analytics.count("Зарегистрировано"));
        equal("Завершено за период", 0, analytics.count("Завершено за период"));
        DateTimeFormatter display = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm:ss");
        String from = LocalDateTime.ofInstant(prepared.from(), browserZone).format(display);
        String to = LocalDateTime.ofInstant(prepared.to(), browserZone).format(display);
        equal("Дата и время исторического среза", "Состояние на " + to, analytics.stateHeading());
        List<TrendRow> rows = uiStep("Раскрыть значения графика динамики инцидентов", analytics::showIncidentTrendValues);

        // Проверка: часовой интервал графика содержит ту же регистрацию и ноль завершений.
        snapshot("Таблица динамики инцидентов", rows);
        equal("Регистрация в часовом интервале", List.of(new TrendRow(from, to, 1, 0)), rows);
    }
}
