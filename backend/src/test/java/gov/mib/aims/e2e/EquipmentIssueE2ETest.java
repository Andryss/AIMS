package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.EquipmentMovementPage;
import gov.mib.aims.e2e.pages.EquipmentWarehousePage;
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
@Story("Обработка заявки на оборудование")
@DisplayName("UC12. Обработка заявки на оборудование")
@Import(EquipmentProcurementFixtures.class)
class EquipmentIssueE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures warehouse;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC12 Завхоз выдаёт нейралайзер выбранному сотруднику")
    @Description("Завхоз обрабатывает заявку и выдаёт выбранный нейралайзер оперативному агенту.")
    void shouldIssueEquipmentToEmployee(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.3.2, 3.1.3.3, 3.1.4.1");
        // Подготовка: открытый инцидент, ожидающая заявка и доступный экземпляр.
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account storekeeper = fixtures.account("storekeeper", "storekeeper");
        Account recipient = fixtures.account("agent", "agent");
        PreparedIncident incident = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        EquipmentMovementEntity pending = warehouse.pendingIssue(incident.id(), operator);
        EquipmentEntity equipment = warehouse.availableEquipment("Нейралайзер E2E UC12", "E2E-UC12-ISSUE");
        long movementId = pending.getId();
        snapshot("Исходная заявка", pending);
        snapshot("Доступный экземпляр", equipment);
        new LoginPage(driver, baseUrl()).authenticate(storekeeper);
        Allure.step("Выполнен вход под завхозом (" + storekeeper.login() + ")");
        EquipmentMovementPage page = new EquipmentMovementPage(driver);

        // Действие: принятие в обработку, выбор экземпляра и выдача сотруднику.
        uiStep("Открыть Движение оборудования", page::openMovements);
        uiStep("Выбрать ожидающую заявку на нейралайзер", () -> page.openMovement(movementId));
        equal("Исходный статус", "В ожидании", page.status());
        equal("Инцидент заявки", true, page.detail("Инцидент").contains("Инцидент #" + incident.id()));
        equal("Тип заявки", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Количество заявки", "1", page.detail("Запрошено"));
        uiStep("Принять заявку в обработку", page::process);
        uiStep("Выбрать Выполнена и открыть форму выдачи", page::openIssueCompletion);
        uiStep("Выбрать экземпляр по серийному номеру", () -> page.selectEquipment(equipment.getSerialNumber()));
        equal("Выбран один экземпляр из одного", true, page.selection().contains("Выбрано: 1 из 1"));
        uiStep("Найти получателя по префиксу логина", () -> page.searchRecipient("ag"));
        uiStep("Выбрать оперативного агента получателем", () -> page.selectRecipient(recipient.login()));
        uiStep("Выдать оборудование сотруднику", page::completeIssue);

        // Проверки: заявка, состояние склада, держатель, связь выдачи и история.
        String issuedRow = uiStep("Прочитать оборудование выполненной заявки", () -> page.issuedEquipmentRow(equipment.getSerialNumber()));
        equal("Экземпляр в заявке выдан", true, issuedRow.contains("Выдано"));
        uiStep("Вернуться в Движение оборудования", page::openMovements);
        String completedRow = uiStep("Прочитать статус заявки в списке", () -> page.movementRow(movementId));
        equal("В списке заявка выполнена", true, completedRow.contains("Выполнена"));
        uiStep("Повторно открыть выполненную заявку", () -> page.openMovement(movementId));
        equal("Дата выдачи отображается", false, page.detail("Выполнена").isBlank());
        equal("Получатель в карточке", recipient.login(), page.detail("Получатель"));
        equal("Доступен возврат", true, page.returnAvailable());
        EquipmentWarehousePage stock = new EquipmentWarehousePage(driver);
        uiStep("Перейти на Склад", stock::openWarehouse);
        uiStep("Найти выданный экземпляр", () -> stock.search(equipment.getSerialNumber(), 1));
        String stockRow = uiStep("Прочитать состояние и держателя на складе", () -> stock.equipmentRow(equipment.getSerialNumber()));
        equal("Склад показывает выдачу", true, stockRow.contains("Выдано"));
        equal("Склад показывает держателя", true, stockRow.contains(recipient.login()));
        uiStep("Открыть карточку выданного экземпляра", () -> stock.openEquipment(equipment.getSerialNumber()));
        String history = uiStep("Прочитать историю выдачи сотруднику", () -> stock.history("Выдача сотруднику"));
        equal("Автор выдачи в истории", true, history.contains(storekeeper.login()));
        equal("История ссылается на выполненную заявку", true, stock.historyLinksMovement(movementId));
        uiStep("Открыть все движения выбранного экземпляра", () -> stock.openAllMovements(equipment.getId()));
        equal("В движениях экземпляра присутствует выдача", true, page.movementRow(movementId).contains("Выполнена"));
        EquipmentMovementEntity saved = warehouse.movement(movementId);
        EquipmentEntity issued = warehouse.equipmentBySerial(equipment.getSerialNumber());
        snapshot("Выполненная заявка в БД", saved);
        snapshot("Выданный экземпляр в БД", issued);
        equal("Сохранённый статус заявки", EquipmentMovementStatus.COMPLETED, saved.getStatus());
        equal("Сохранённый получатель", recipient.id(), saved.getResponsibleUserId());
        equal("Дата выполнения сохранена", true, saved.getCompletedAt() != null);
        equal("Состав выдачи", List.of(equipment.getId()), warehouse.movementEquipmentIds(movementId));
        equal("Сохранённое состояние экземпляра", EquipmentStatus.ISSUED, issued.getStatus());
        equal("Сохранённый держатель", recipient.id(), issued.getHolderUserId());
        equal("Текущая выдача экземпляра", movementId, issued.getCurrentIssueMovementId());
    }
}
