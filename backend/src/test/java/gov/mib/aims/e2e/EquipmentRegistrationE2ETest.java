package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.e2e.E2EFixtures.Account;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с оборудованием")
@Story("Учёт оборудования")
@DisplayName("UC10. Учёт оборудования")
@Import(EquipmentProcurementFixtures.class)
class EquipmentRegistrationE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures warehouse;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC10 Завхоз регистрирует новый экземпляр существующей модели")
    @Description("Завхоз регистрирует новый экземпляр оборудования существующей модели.")
    void shouldRegisterEquipment(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.3.3");
        // Подготовка: один экземпляр модели на складе и учётная запись из seed.
        startBrowser(browser);
        Account storekeeper = fixtures.account("storekeeper", "storekeeper");
        String model = "Нейралайзер E2E UC10";
        String serial = "E2E-UC10-NEW";
        snapshot("Исходный экземпляр", warehouse.availableEquipment(model, "E2E-UC10-EXISTING"));
        new LoginPage(driver, baseUrl()).authenticate(storekeeper);
        Allure.step("Выполнен вход под завхозом (" + storekeeper.login() + ")");
        EquipmentWarehousePage page = new EquipmentWarehousePage(driver);

        // Действие: поиск модели, фильтрация и регистрация нового экземпляра.
        uiStep("Перейти на вкладку Склад", page::openWarehouse);
        uiStep("Найти единственный экземпляр проверяемой модели", () -> page.search(model, 1));
        uiStep("Выбрать состояние На складе", () -> page.filterAvailable(1));
        uiStep("Открыть форму Добавить оборудование", page::openCreate);
        uiStep("Указать тип, модель и новый серийный номер", () -> page.fillEquipment("NEURALYZER", model, serial));
        uiStep("Сохранить экземпляр и увидеть два оборудования в результатах", () -> page.saveNew(2));
        uiStep("Найти созданный экземпляр по серийному номеру", () -> page.search(serial, 1));
        String row = uiStep("Прочитать строку нового экземпляра", () -> page.equipmentRow(serial));
        uiStep("Открыть карточку созданного оборудования", () -> page.openEquipment(serial));

        // Проверки: сохранённые реквизиты, складское состояние и событие регистрации.
        equal("Состояние экземпляра в списке", true, row.contains("На складе"));
        equal("Модель в карточке", model, page.model());
        equal("Тип в карточке", "Нейралайзер", page.detail("Тип"));
        equal("Серийный номер в карточке", serial, page.detail("Серийный номер"));
        equal("Статус в карточке", "На складе", page.detail("Статус"));
        String history = uiStep("Прочитать историю добавления на склад", () -> page.history("Добавлено на склад"));
        equal("Автор регистрации в истории", true, history.contains(storekeeper.login()));
        EquipmentEntity saved = warehouse.equipmentBySerial(serial);
        snapshot("Сохранённый экземпляр", saved);
        equal("Сохранённый тип", EquipmentType.NEURALYZER, saved.getType());
        equal("Сохранённая модель", model, saved.getModel());
        equal("Сохранённый статус", EquipmentStatus.AVAILABLE, saved.getStatus());
        equal("На складе нет держателя", null, saved.getHolderUserId());
        equal("Экземпляр не связан с выдачей", null, saved.getCurrentIssueMovementId());
    }
}
