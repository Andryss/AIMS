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

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инцидентами")
@Story("Выполнение инцидента")
@DisplayName("UC5. Выполнение инцидента")
class IncidentExecutionE2ETest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC5 Ответственный агент начинает выполнение инцидента")
    @Description("Ответственный агент открывает подготовленный инцидент и начинает оперативные мероприятия.")
    void shouldStartExecution(@Param("Браузер") E2EBrowser browser) {
        // Подготовка данных и авторизованной сессии.
        Allure.parameter("Связанные требования", "3.1.1.2, 3.1.5.1");
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account analyst = fixtures.account("analyst", "analyst");
        Account agent = fixtures.account("agent", "agent");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        fixtures.completeAnalysis(prepared.id(), analyst, fixtures.alien("Слизень"));
        fixtures.prepareOperation(prepared.id(), agent, fixtures.account("agent2", "agent2"), IncidentStatus.PREPARED_FOR_EXECUTION);
        snapshot("Подготовленная операция", fixtures.incident(prepared.id()));
        new LoginPage(driver, baseUrl()).authenticate(agent);
        Allure.step("Выполнен вход под ответственным агентом (" + agent.login() + ")");

        // Действие: начало выполнения.
        IncidentDetailsPage card = new IncidentDetailsPage(driver, baseUrl());
        uiStep("Открыть подготовленный инцидент", () -> card.open(prepared.id()));
        equal("Исходный статус", IncidentStatus.PREPARED_FOR_EXECUTION, card.readStatus());
        uiStep("Начать выполнение инцидента", () -> card.changeStatus(IncidentStatus.EXECUTING));

        // Проверки сохранённого статуса и истории.
        uiStep("Повторно открыть выполняемый инцидент", () -> card.open(prepared.id()));
        equal("Статус в карточке", IncidentStatus.EXECUTING, card.readStatus());
        equal("Сохранённый статус", IncidentStatus.EXECUTING, fixtures.incident(prepared.id()).getStatus());
        List<IncidentDetailsPage.HistoryEntry> history = uiStep("Открыть историю начала выполнения", () -> card.readHistory(4));
        snapshot("История выполнения", history);
        equal("Автор перехода", agent.login(), history.get(3).author());
        equal("Переход статуса", "Подготовлен к выполнению → Выполняется", history.get(3).changes().get("Статус"));
    }
}
