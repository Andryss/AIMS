package gov.mib.aims.e2e;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentAutomatedAnalysis;
import gov.mib.aims.e2e.pages.IncidentAutomatedAnalysis.ThreatContext;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentDetailsPage.HistoryEntry;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инцидентами")
@Story("Автоматическое определение уровня угрозы инцидента")
@DisplayName("UC20. Автоматическое определение уровня угрозы инцидента")
@Import(KnowledgeAnalysisFixtures.class)
class IncidentThreatCalculationE2ETest extends BaseE2ETest {
    @Autowired
    private KnowledgeAnalysisFixtures analysisFixtures;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Аналитик рассчитывает и принимает уровень угрозы 3")
    @Description("Аналитик рассчитывает и принимает уровень угрозы инцидента.")
    void shouldCalculateAcceptAndPersistThreatWithHistory(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.1.7");
        // Подготовка незавершённого инцидента без вида и пострадавших с исходной угрозой 1.
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account analyst = fixtures.account("analyst", "analyst");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        analysisFixtures.initialThreat(prepared, operator);
        snapshot("Исходный инцидент и ожидаемый расчёт", Map.of("incident", prepared, "initialThreat", 1,
                "victims", 0, "calculatedThreat", 3));
        IncidentsPage incidents = new LoginPage(driver, baseUrl()).signIn(analyst);
        Allure.step("Выполнен вход под аналитиком (analyst)");

        // Действия: открыть карточку, получить расчёт и принять его.
        IncidentDetailsPage card = uiStep("Выбрать незавершённый инцидент", () -> incidents.openByLocation(prepared.input().location()));
        IncidentAutomatedAnalysis analysis = new IncidentAutomatedAnalysis(driver);
        equal("Исходные поля для расчёта", new ThreatContext("Подозрение на контакт", "0", 1, false), analysis.threatContext());
        int proposed = uiStep("Рассчитать уровень угрозы", analysis::calculateThreat);
        equal("Предложенный уровень угрозы", 3, proposed);
        Map<String, String> reasons = uiStep("Просмотреть причины расчёта угрозы", analysis::reasons);
        equal("Базовая угроза и поправки", Map.of("Базовая угроза", "+3", "Подозрение на контакт", "0", "Пострадавшие", "0"), reasons);
        uiStep("Принять рассчитанный уровень угрозы", () -> analysis.acceptThreat(3));
        equal("Принятый уровень угрозы", 3, analysis.savedThreat());

        // Проверки постусловий: повторное открытие и история перехода 1 → 3.
        IncidentsPage list = uiStep("Вернуться к списку инцидентов", card::backToList);
        IncidentDetailsPage reopened = uiStep("Повторно выбрать инцидент", () -> list.openByLocation(prepared.input().location()));
        equal("Сохранённая угроза после повторного открытия", 3, analysis.savedThreat());
        List<HistoryEntry> history = uiStep("Открыть историю расчёта угрозы", () -> reopened.readHistory(3));
        snapshot("История после принятия угрозы", history);
        HistoryEntry change = history.stream().filter(entry -> entry.author().equals(analyst.login()))
                .filter(entry -> entry.changes().containsKey("Уровень угрозы")).findFirst().orElseThrow();
        equal("Изменение угрозы в истории", "1 → 3", change.changes().get("Уровень угрозы"));
        equal("Автор изменения угрозы", analyst.login(), change.author());
        equal("Время изменения отображается", true, change.heading().matches("(?s).*\\d{2}\\.\\d{2}\\.\\d{4}.*\\d{2}:\\d{2}.*"));
    }
}
