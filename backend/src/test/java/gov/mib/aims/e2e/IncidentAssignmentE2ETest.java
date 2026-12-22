package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentAssignmentsPage;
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
@Story("Назначение ответственных за инцидент")
@DisplayName("UC3. Назначение ответственных за инцидент")
class IncidentAssignmentE2ETest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC3 Агент назначает команду и подготавливает инцидент к выполнению")
    @Description("Агент проверяет оборудование, назначает ответственного и исполнителя, подготавливает операцию.")
    void shouldPrepareIncidentWithAssignedTeam(@Param("Браузер") E2EBrowser browser) {
        // Подготовка данных и авторизованной сессии.
        Allure.parameter("Связанные требования", "3.1.1.2, 3.1.1.3, 3.1.3.1");
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account analyst = fixtures.account("analyst", "analyst");
        Account agent = fixtures.account("agent", "agent");
        Account responsible = fixtures.account("agent2", "agent2");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        fixtures.completeAnalysis(prepared.id(), analyst, fixtures.alien("Слизень"));
        snapshot("Исходный инцидент", fixtures.incident(prepared.id()));
        new LoginPage(driver, baseUrl()).authenticate(agent);
        Allure.step("Выполнен вход под оперативным агентом (" + agent.login() + ")");

        // Действия: подготовка операции и выбор сотрудников.
        IncidentDetailsPage card = new IncidentDetailsPage(driver, baseUrl());
        IncidentAssignmentsPage assignments = new IncidentAssignmentsPage(driver);
        uiStep("Открыть инцидент с результатами анализа", () -> card.open(prepared.id()));
        uiStep("Начать подготовку к выполнению", () -> card.changeStatus(IncidentStatus.PREPARATION_FOR_EXECUTION));
        uiStep("Посмотреть заявки на оборудование", assignments::openEquipmentRequests);
        equal("Заявки пока отсутствуют", true, assignments.equipmentRequestsText().contains("Заявок на оборудование пока нет"));
        uiStep("Начать назначение ответственного", assignments::editResponsible);
        uiStep("Открыть выбор ответственного", assignments::openResponsiblePicker);
        uiStep("Найти ответственного", () -> assignments.search(responsible.login()));
        uiStep("Выбрать ответственного", () -> assignments.select(responsible.login()));
        uiStep("Подтвердить выбор ответственного", assignments::confirmSelection);
        uiStep("Сохранить ответственного в карточке", () -> assignments.saveResponsible(responsible.login()));
        uiStep("Начать назначение исполнителей", assignments::editExecutors);
        uiStep("Открыть выбор исполнителей", assignments::openExecutorPicker);
        uiStep("Найти исполнителя", () -> assignments.search(agent.login()));
        uiStep("Выбрать исполнителя", () -> assignments.select(agent.login()));
        uiStep("Подтвердить выбор исполнителя", assignments::confirmSelection);
        uiStep("Сохранить исполнителей в карточке", () -> assignments.saveExecutors(agent.login()));
        uiStep("Подготовить инцидент к выполнению", () -> card.changeStatus(IncidentStatus.PREPARED_FOR_EXECUTION));

        // Проверки сохранённых назначений, статуса и истории.
        uiStep("Повторно открыть подготовленный инцидент", () -> card.open(prepared.id()));
        equal("Ответственный в карточке", responsible.login(), assignments.readResponsible());
        equal("Исполнители в карточке", List.of(agent.login()), assignments.readExecutors());
        equal("Статус в карточке", IncidentStatus.PREPARED_FOR_EXECUTION, card.readStatus());
        IncidentEntity actual = fixtures.incident(prepared.id());
        snapshot("Сохранённый инцидент", actual);
        equal("Ответственный сохранён", responsible.id(), actual.getResponsibleUserId());
        equal("Исполнители сохранены", List.of(agent.id()), actual.getExecutorUserIds());
        List<IncidentDetailsPage.HistoryEntry> history = uiStep("Открыть историю подготовки операции", () -> card.readHistory(6));
        equal("Автор последнего изменения", agent.login(), history.get(5).author());
        equal("Итоговый переход", "Подготовка к выполнению → Подготовлен к выполнению", history.get(5).changes().get("Статус"));
    }
}
