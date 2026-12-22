package gov.mib.aims.e2e;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentsPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инцидентами")
@Story("Просмотр истории изменений инцидента")
@DisplayName("UC9. Просмотр истории изменений инцидента")
class IncidentHistoryE2ETest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC9 Сотрудник просматривает авторов и изменения инцидента")
    @Description("Сотрудник открывает инцидент и просматривает историю его создания и анализа.")
    void shouldShowIncidentChangeHistory(@Param("Браузер") E2EBrowser browser) {
        // Подготовка истории с разными авторами и вход сотрудника.
        Allure.parameter("Связанные требования", "3.1.1.4");
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account analyst = fixtures.account("analyst", "analyst");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        fixtures.completeAnalysis(prepared.id(), analyst, fixtures.alien("Слизень"));
        snapshot("Инцидент с историей", fixtures.incident(prepared.id()));
        new LoginPage(driver, baseUrl()).authenticate(analyst);
        Allure.step("Выполнен вход под аналитиком (" + analyst.login() + ")");

        // Действия: открыть карточку из списка и прочитать историю.
        IncidentsPage list = uiStep("Открыть список инцидентов", () -> new IncidentsPage(driver, baseUrl()));
        IncidentDetailsPage card = uiStep("Открыть инцидент с изменениями", () -> list.openByLocation(prepared.input().location()));
        List<IncidentDetailsPage.HistoryEntry> history = uiStep("Открыть историю изменений", () -> card.readHistory(2));

        // Проверки авторов, времени, исходных данных и перехода статуса.
        snapshot("Видимая история инцидента", history);
        equal("Количество записей", 2, history.size());
        equal("Автор создания", operator.login(), history.get(0).author());
        equal("Первая запись отмечена как создание", true, history.get(0).heading().startsWith("Создание инцидента"));
        equal("Дата и время создания отображаются", true, history.get(0).heading().matches("(?s).*\\d{2}\\.\\d{2}\\.\\d{4}.*\\d{2}:\\d{2}.*"));
        equal("Автор анализа", analyst.login(), history.get(1).author());
        equal("Дата и время изменения отображаются", true, history.get(1).heading().matches("(?s).*\\d{2}\\.\\d{2}\\.\\d{4}.*\\d{2}:\\d{2}.*"));
        equal("Предыдущий и новый статусы", "Готов к анализу → Готов к выполнению", history.get(1).changes().get("Статус"));
        equal("Создание содержит место события", prepared.input().location(), history.get(0).changes().get("Место"));
        equal("История соответствует текущей карточке", IncidentStatus.READY_FOR_EXECUTION, card.readStatus());
    }
}
