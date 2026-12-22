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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с тендерами")
@Story("Изменение тендера")
@DisplayName("UC15. Изменение тендера")
@Import(EquipmentProcurementFixtures.class)
class ProcurementTenderEditingE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures procurement;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC15 Менеджер уточняет тип оборудования и условия потребности")
    @Description("Менеджер закупок уточняет тип оборудования и условия закупочной потребности.")
    void shouldEditTenderNeed(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.4.4");
        // Подготовка: потребность на один нейтрализатор для общего склада.
        startBrowser(browser);
        Account storekeeper = fixtures.account("storekeeper", "storekeeper");
        Account manager = fixtures.account("tender_manager", "admin");
        TenderEntity initial = procurement.tender(storekeeper, EquipmentType.NEUTRALIZER, 1, TenderStatus.NEED);
        snapshot("Исходная потребность", initial);
        String conditions = "Поставка за 7 дней";
        new LoginPage(driver, baseUrl()).authenticate(manager);
        Allure.step("Выполнен вход под менеджером закупок (" + manager.login() + ")");
        ProcurementTenderPage page = new ProcurementTenderPage(driver);

        // Действие: изменение типа и условий закупки в форме редактирования.
        uiStep("Перейти на вкладку Тендеры", page::openTenders);
        uiStep("Выбрать потребность на нейтрализатор", () -> page.openTender(initial.getId()));
        equal("Исходный тип", "Нейтрализатор", page.detail("Тип оборудования"));
        equal("Исходное количество", "1", page.detail("Количество оборудования"));
        equal("Общий склад", "—", page.detail("Инцидент-основание"));
        uiStep("Открыть форму Редактировать тендер", page::openEdit);
        equal("В форме загружен исходный тип", "NEUTRALIZER", page.formValue("Тип оборудования"));
        equal("В форме загружено исходное количество", "1", page.formValue("Количество оборудования"));
        uiStep("Указать нейралайзер, количество один и новые условия", () -> page.fillTender("NEURALYZER", 1, conditions));
        uiStep("Сохранить изменения тендера", page::saveTender);
        equal("Условия обновлены в карточке", conditions, page.detail("Условия закупки"));

        // Проверки: изменённые реквизиты сохраняются, основание и автор остаются прежними.
        uiStep("Вернуться к списку тендеров", page::backToList);
        String row = uiStep("Прочитать обновлённый тендер в списке", () -> page.tenderRow(initial.getId()));
        equal("В списке указан новый тип", true, row.contains("Нейралайзер"));
        uiStep("Повторно открыть изменённый тендер", () -> page.openTender(initial.getId()));
        equal("Тип после повторного открытия", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Количество после повторного открытия", "1", page.detail("Количество оборудования"));
        equal("Условия после повторного открытия", conditions, page.detail("Условия закупки"));
        equal("Статус потребности сохранён", "Потребность", page.status());
        TenderEntity saved = procurement.tender(initial.getId());
        snapshot("Изменённая потребность в БД", saved);
        equal("Сохранённый тип", EquipmentType.NEURALYZER, saved.getEquipmentType());
        equal("Сохранённое количество", 1, saved.getQuantity());
        equal("Сохранённые условия", conditions, saved.getConditions());
        equal("Сохранённый статус", TenderStatus.NEED, saved.getStatus());
        equal("Автор потребности не меняется", storekeeper.id(), saved.getCreatedByUserId());
        equal("Основание общего склада не меняется", null, saved.getIncidentId());
    }
}
