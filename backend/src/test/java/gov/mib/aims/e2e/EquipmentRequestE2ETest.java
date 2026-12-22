package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.model.EquipmentMovementOperation;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.EquipmentMovementPage;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с оборудованием")
@Story("Создание заявки на оборудование")
@DisplayName("UC11. Создание заявки на оборудование")
@Import(EquipmentProcurementFixtures.class)
class EquipmentRequestE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures warehouse;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC11 Оператор запрашивает оборудование для инцидента")
    @Description("Оператор создаёт заявку на выдачу одного нейралайзера для незавершённого инцидента.")
    void shouldRequestEquipmentForIncident(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.3.1");
        // Подготовка: открытый инцидент и две учётные записи из seed.
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account storekeeper = fixtures.account("storekeeper", "storekeeper");
        PreparedIncident incident = fixtures.createIncident(operator, IncidentStatus.DRAFT,
                fixtures.incidentInput(), browserZone, List.of());
        snapshot("Инцидент для заявки", incident);
        String comment = "Нейралайзер для оперативной группы";
        new LoginPage(driver, baseUrl()).authenticate(operator);
        Allure.step("Выполнен вход под оператором мониторинга (" + operator.login() + ")");
        EquipmentMovementPage page = new EquipmentMovementPage(driver);

        // Действие: создание заявки через вкладку оборудования инцидента.
        uiStep("Открыть незавершённый инцидент из списка", () ->
                new IncidentsPage(driver, baseUrl()).openByLocation(incident.input().location()));
        uiStep("Открыть вкладку Оборудование инцидента", page::openIncidentEquipment);
        uiStep("Открыть форму Заявка на выдачу", page::openCreateIssue);
        uiStep("Запросить один нейралайзер с комментарием", () -> page.fillIssue("NEURALYZER", 1, comment));
        long movementId = uiStep("Создать заявку на выдачу", page::submitIssue);
        String initialRow = uiStep("Прочитать созданную заявку в инциденте", () -> page.movementRow(movementId));
        equal("Новая заявка ожидает обработки", true, initialRow.contains("В ожидании"));
        uiStep("Открыть созданную заявку", () -> page.openMovement(movementId));

        // Проверки: заявка хранит автора, время и основание инцидента.
        equal("Связанный инцидент", true, page.detail("Инцидент").contains("Инцидент #" + incident.id()));
        equal("Автор заявки", operator.login(), page.detail("Автор"));
        equal("Время создания отображается", false, page.detail("Создана").isBlank());
        equal("Тип оборудования", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Запрошенное количество", "1", page.detail("Запрошено"));
        equal("Комментарий", comment, page.detail("Комментарий"));
        // Подготовка сессии следующего участника прецедента.
        page.signOut();
        new LoginPage(driver, baseUrl()).authenticate(storekeeper);
        Allure.step("Выполнен вход под завхозом (" + storekeeper.login() + ")");
        uiStep("Открыть Движение оборудования под завхозом", page::openMovements);
        uiStep("Отфильтровать заявки по инциденту", () -> page.filterIncident(incident.id()));
        String supplyRow = uiStep("Прочитать заявку в списке завхоза", () -> page.movementRow(movementId));
        equal("Завхоз видит нужный тип", true, supplyRow.contains("Нейралайзер"));
        uiStep("Повторно открыть заявку под завхозом", () -> page.openMovement(movementId));
        equal("Завхоз видит ожидающую заявку", "В ожидании", page.status());
        List<String> statuses = uiStep("Открыть доступные значения статуса заявки", page::statusOptions);
        equal("Доступна обработка заявки", true, statuses.contains("Обрабатывается"));
        EquipmentMovementEntity saved = warehouse.movement(movementId);
        snapshot("Сохранённая заявка", saved);
        equal("Сохранённый инцидент", incident.id(), saved.getIncidentId());
        equal("Сохранённый автор", operator.id(), saved.getCreatedByUserId());
        equal("Сохранённая операция", EquipmentMovementOperation.ISSUE, saved.getOperation());
        equal("Сохранённый тип", EquipmentType.NEURALYZER, saved.getEquipmentType());
        equal("Сохранённое количество", 1, saved.getQuantity());
        equal("Сохранённый комментарий", comment, saved.getComment());
        equal("Сохранённый статус", EquipmentMovementStatus.PENDING, saved.getStatus());
    }
}
