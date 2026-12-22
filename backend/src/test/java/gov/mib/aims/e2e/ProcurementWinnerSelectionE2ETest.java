package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.entity.TenderParticipantEntity;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.TenderParticipantStatus;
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
@Story("Выбор победителя тендера")
@DisplayName("UC16. Выбор победителя тендера")
@Import(EquipmentProcurementFixtures.class)
class ProcurementWinnerSelectionE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures procurement;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC16 Менеджер выбирает победителя из двух предложений")
    @Description("Менеджер закупок выбирает предложение ООО Орбита и подтверждает победителя тендера.")
    void shouldSelectTenderWinner(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.4.3");
        // Подготовка: сбор предложений и два независимых участника.
        startBrowser(browser);
        Account manager = fixtures.account("tender_manager", "admin");
        TenderEntity tender = procurement.tender(manager, EquipmentType.NEURALYZER, 1, TenderStatus.COLLECTING_OFFERS);
        TenderParticipantEntity selected = procurement.participant(tender.getId(), manager, "ООО Орбита", "Поставка за 7 дней");
        TenderParticipantEntity competitor = procurement.participant(tender.getId(), manager, "ООО Спектр", "Поставка за 14 дней");
        snapshot("Тендер перед выбором", tender);
        snapshot("Предложения перед выбором", List.of(selected, competitor));
        new LoginPage(driver, baseUrl()).authenticate(manager);
        Allure.step("Выполнен вход под менеджером закупок (" + manager.login() + ")");
        ProcurementTenderPage page = new ProcurementTenderPage(driver);

        // Действие: выбор предложения ООО Орбита и подтверждение результата.
        uiStep("Перейти на вкладку Тендеры", page::openTenders);
        uiStep("Открыть тендер со сбором предложений", () -> page.openTender(tender.getId()));
        equal("Исходный статус", "Сбор предложений", page.status());
        equal("Тип закупки", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Количество закупки", "1", page.detail("Количество оборудования"));
        equal("Предложение Орбиты отображается", true, page.participantRow(selected.getName()).contains(selected.getProposal()));
        uiStep("Выбрать победителем ООО Орбита", () -> page.chooseWinner(selected.getName()));
        equal("В подтверждении выбрана нужная организация", true, page.winnerConfirmation().contains(selected.getName()));
        uiStep("Подтвердить выбор победителя", page::confirmWinner);

        // Проверки: победитель в списке, карточке и сохранённых данных, конкурент не выбран.
        equal("Статус тендера после выбора", "Ожидание поставки", page.status());
        equal("Орбита отмечена победителем", true, page.participantRow(selected.getName()).contains("Победитель"));
        uiStep("Вернуться к списку тендеров", page::backToList);
        String row = uiStep("Прочитать результат выбора в списке", () -> page.tenderRow(tender.getId()));
        equal("Список указывает выбранного участника", true, row.contains("Участник #" + selected.getId()));
        equal("Список указывает ожидание поставки", true, row.contains("Ожидание поставки"));
        uiStep("Повторно открыть тендер с победителем", () -> page.openTender(tender.getId()));
        equal("Ссылка в поле Победитель", "Участник #" + selected.getId(), page.detail("Победитель"));
        uiStep("Перейти по ссылке на победителя", page::followWinner);
        equal("Сохранённый победитель в разделе участников", true, page.participantRow(selected.getName()).contains("Победитель"));
        equal("Второе предложение остаётся участником", true, page.participantRow(competitor.getName()).contains("Участвует"));
        TenderEntity savedTender = procurement.tender(tender.getId());
        List<TenderParticipantEntity> savedParticipants = procurement.participants(tender.getId());
        snapshot("Тендер после выбора в БД", savedTender);
        snapshot("Участники после выбора в БД", savedParticipants);
        equal("Сохранённый статус тендера", TenderStatus.AWAITING_DELIVERY, savedTender.getStatus());
        equal("Сохранён ровно один победитель", List.of(selected.getId()), savedParticipants.stream()
                .filter(item -> item.getStatus() == TenderParticipantStatus.WINNER).map(TenderParticipantEntity::getId).toList());
        equal("Второй участник не изменён", TenderParticipantStatus.PARTICIPATING, savedParticipants.stream()
                .filter(item -> item.getId().equals(competitor.getId())).findFirst().orElseThrow().getStatus());
        equal("Условия закупки сохранены", tender.getConditions(), savedTender.getConditions());
    }
}
