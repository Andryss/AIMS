package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.TenderStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.LoginPage;
import gov.mib.aims.e2e.pages.ProcurementTenderPage;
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

@Feature("Работа с тендерами")
@Story("Создание тендера на закупку оборудования")
@DisplayName("UC13. Создание тендера на закупку оборудования")
@Import(EquipmentProcurementFixtures.class)
class ProcurementTenderCreationE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures procurement;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC13 Завхоз создаёт потребность для менеджера закупок")
    @Description("Завхоз создаёт потребность в закупке двух нейралайзеров для общего склада.")
    void shouldCreateTenderForWarehouse(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.4.1");
        // Подготовка: учётные записи завхоза и менеджера закупок из seed.
        startBrowser(browser);
        Account storekeeper = fixtures.account("storekeeper", "storekeeper");
        Account manager = fixtures.account("tender_manager", "admin");
        String conditions = "Поставка двух нейралайзеров за 7 дней";
        new LoginPage(driver, baseUrl()).authenticate(storekeeper);
        Allure.step("Выполнен вход под завхозом (" + storekeeper.login() + ")");
        ProcurementTenderPage page = new ProcurementTenderPage(driver);

        // Действие: создание закупочной потребности через UI.
        uiStep("Перейти на вкладку Тендеры", page::openTenders);
        uiStep("Открыть форму Создать тендер", page::openCreate);
        uiStep("Указать два нейралайзера и условия закупки", () -> page.fillTender("NEURALYZER", 2, conditions));
        long tenderId = uiStep("Сохранить новый тендер", page::saveTender);

        // Проверки: потребность доступна менеджеру с исходными реквизитами.
        equal("Начальный статус тендера", "Потребность", page.status());
        equal("Закупка предназначена для общего склада", "—", page.detail("Инцидент-основание"));
        // Подготовка сессии следующего участника прецедента.
        page.signOut();
        new LoginPage(driver, baseUrl()).authenticate(manager);
        Allure.step("Выполнен вход под менеджером закупок (" + manager.login() + ")");
        uiStep("Перейти к тендерам под менеджером закупок", page::openTenders);
        String row = uiStep("Найти созданную потребность в списке", () -> page.tenderRow(tenderId));
        equal("Менеджер видит статус потребности", true, row.contains("Потребность"));
        uiStep("Открыть созданный тендер под менеджером закупок", () -> page.openTender(tenderId));
        equal("Тип закупки", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Количество закупки", "2", page.detail("Количество оборудования"));
        equal("Условия закупки", conditions, page.detail("Условия закупки"));
        equal("Автор потребности", storekeeper.login(), page.detail("Автор"));
        List<String> statuses = uiStep("Открыть доступные значения статуса тендера", page::statusOptions);
        equal("Менеджеру доступен сбор предложений", true, statuses.contains("Сбор предложений"));
        TenderEntity saved = procurement.tender(tenderId);
        snapshot("Сохранённая закупочная потребность", saved);
        equal("Сохранённый тип", EquipmentType.NEURALYZER, saved.getEquipmentType());
        equal("Сохранённое количество", 2, saved.getQuantity());
        equal("Сохранённые условия", conditions, saved.getConditions());
        equal("Сохранённый статус", TenderStatus.NEED, saved.getStatus());
        equal("Сохранённый автор", storekeeper.id(), saved.getCreatedByUserId());
        equal("Инцидент не задан", null, saved.getIncidentId());
        equal("Заявка на выдачу не задана", null, saved.getEquipmentMovementId());
    }
}
