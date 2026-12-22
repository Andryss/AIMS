package gov.mib.aims.e2e;

import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.AnalyticsDashboardPage;
import gov.mib.aims.e2e.pages.AnalyticsDashboardPage.Inventory;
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

import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Аналитика")
@Story("Просмотр аналитики по оборудованию")
@DisplayName("UC22. Просмотр аналитики по оборудованию")
@Import(AnalyticsBusinessFixtures.class)
class EquipmentInventoryAnalyticsE2ETest extends BaseE2ETest {
    @Autowired
    private AnalyticsBusinessFixtures analyticsFixtures;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Руководитель просматривает остатки оборудования и фильтрует нейралайзеры")
    @Description("Руководитель просматривает остатки оборудования и выбирает тип оборудования.")
    void shouldFilterEquipmentInventoryAndKeepSummaryConsistent(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.3.4");
        // Подготовка двух нейралайзеров и одного нейтрализатора со снимками истории.
        startBrowser(browser);
        Account management = fixtures.account("management", "admin");
        analyticsFixtures.inventory(fixtures.account("storekeeper", "storekeeper"));
        Map<String, Inventory> expected = Map.of("Нейралайзер", new Inventory(2, 0, 2), "Нейтрализатор", new Inventory(1, 0, 1));
        snapshot("Ожидаемые остатки по типам", expected);
        new LoginPage(driver, baseUrl()).authenticate(management);
        Allure.step("Выполнен вход под руководителем (management)");

        // Действия: переход к складу и выбор типа оборудования.
        AnalyticsDashboardPage analytics = new AnalyticsDashboardPage(driver);
        uiStep("Перейти на вкладку «Аналитика»", analytics::open);
        equal("Первым открыт раздел инцидентов", "Инциденты", analytics.selectedDashboard());
        uiStep("Выбрать раздел «Склад»", () -> analytics.selectDashboard("equipment"));
        Map<String, Inventory> initial = analytics.inventory();
        equal("Исходные остатки обоих типов", expected, initial);
        uiStep("Выбрать тип оборудования «Нейралайзер»", () -> analytics.filterEquipment("NEURALYZER"));

        // Проверка: таблица содержит один тип, суммарный показатель согласован с исходным остатком.
        Map<String, Inventory> filtered = analytics.inventory();
        snapshot("Остатки после фильтрации", filtered);
        equal("Строка нейралайзера после фильтра", Map.of("Нейралайзер", initial.get("Нейралайзер")), filtered);
        equal("Всего оборудования совпадает с исходным остатком нейралайзеров", initial.get("Нейралайзер").total(),
                analytics.count("Всего оборудования"));
    }
}
