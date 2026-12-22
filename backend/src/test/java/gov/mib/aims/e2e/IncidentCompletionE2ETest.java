package gov.mib.aims.e2e;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инцидентами")
@Story("Завершение инцидента")
@DisplayName("UC6. Завершение инцидента")
class IncidentCompletionE2ETest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC6 Ответственный агент завершает инцидент без открытых заявок")
    @Description("Ответственный агент завершает оперативные мероприятия и закрывает инцидент.")
    void shouldCompleteIncident(@Param("Браузер") E2EBrowser browser) {
        // Подготовка данных и авторизованной сессии.
        Allure.parameter("Связанные требования", "3.1.1.2");
        startBrowser(browser);
        Account agent = fixtures.account("agent", "agent");
        PreparedIncident prepared = fixtures.createIncident(fixtures.account("operator", "operator"), IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        fixtures.completeAnalysis(prepared.id(), fixtures.account("analyst", "analyst"), fixtures.alien("Слизень"));
        fixtures.prepareOperation(prepared.id(), agent, fixtures.account("agent2", "agent2"), IncidentStatus.EXECUTING);
        snapshot("Выполняемый инцидент без заявок", fixtures.incident(prepared.id()));
        new LoginPage(driver, baseUrl()).authenticate(agent);
        Allure.step("Выполнен вход под ответственным агентом (" + agent.login() + ")");

        // Действие: завершение операции.
        IncidentDetailsPage card = new IncidentDetailsPage(driver, baseUrl());
        uiStep("Открыть выполняемый инцидент", () -> card.open(prepared.id()));
        uiStep("Завершить выполнение инцидента", () -> card.changeStatus(IncidentStatus.EXECUTION_COMPLETED));

        // Проверки сохранения, запрета изменений и истории.
        uiStep("Повторно открыть завершённый инцидент", () -> card.open(prepared.id()));
        equal("Статус в карточке", IncidentStatus.EXECUTION_COMPLETED, card.readStatus());
        equal("Сохранённый статус", IncidentStatus.EXECUTION_COMPLETED, fixtures.incident(prepared.id()).getStatus());
        equal("Статус недоступен для изменения", false, driver.findElement(By.cssSelector("#incident-status select")).isEnabled());
        List<IncidentDetailsPage.HistoryEntry> history = uiStep("Открыть историю завершения", () -> card.readHistory(4));
        snapshot("История завершения", history);
        equal("Автор завершения", agent.login(), history.get(3).author());
        equal("Переход в истории", "Выполняется → Выполнение завершено", history.get(3).changes().get("Статус"));
    }
}
