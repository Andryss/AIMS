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
@Story("Добавление участника тендера")
@DisplayName("UC14. Добавление участника тендера")
@Import(EquipmentProcurementFixtures.class)
class ProcurementParticipantE2ETest extends BaseE2ETest {
    @Autowired
    private EquipmentProcurementFixtures procurement;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC14 Менеджер добавляет первое предложение участника")
    @Description("Менеджер закупок добавляет организацию и её первое предложение в тендер.")
    void shouldAddTenderParticipant(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.4.2");
        // Подготовка: тендер без предложений в состоянии сбора.
        startBrowser(browser);
        Account manager = fixtures.account("tender_manager", "admin");
        TenderEntity tender = procurement.tender(manager, EquipmentType.NEURALYZER, 1, TenderStatus.COLLECTING_OFFERS);
        snapshot("Тендер для первого предложения", tender);
        String organization = "ООО Орбита";
        String proposal = "Поставка за 7 дней";
        new LoginPage(driver, baseUrl()).authenticate(manager);
        Allure.step("Выполнен вход под менеджером закупок (" + manager.login() + ")");
        ProcurementTenderPage page = new ProcurementTenderPage(driver);

        // Действие: добавление предложения через карточку тендера.
        uiStep("Перейти на вкладку Тендеры", page::openTenders);
        uiStep("Открыть тендер со сбором предложений", () -> page.openTender(tender.getId()));
        equal("Исходный статус", "Сбор предложений", page.status());
        equal("Тип закупки", "Нейралайзер", page.detail("Тип оборудования"));
        equal("Количество закупки", "1", page.detail("Количество оборудования"));
        equal("Предложений ещё нет", true, page.participants().contains("Предложений пока нет"));
        uiStep("Открыть форму Добавить участника", page::openAddParticipant);
        uiStep("Ввести организацию и текст предложения", () -> page.fillParticipant(organization, proposal));
        uiStep("Сохранить предложение участника", () -> page.saveParticipant(organization));
        equal("Новый участник участвует в тендере", true, page.participantRow(organization).contains("Участвует"));

        // Проверки: предложение сохраняется при повторном открытии и доступно для выбора.
        uiStep("Вернуться к списку тендеров", page::backToList);
        uiStep("Повторно открыть тендер с предложением", () -> page.openTender(tender.getId()));
        String row = uiStep("Прочитать сохранённое предложение", () -> page.participantRow(organization));
        equal("Текст предложения сохранён в интерфейсе", true, row.contains(proposal));
        equal("Доступен выбор победителя", true, page.winnerSelectionAvailable(organization));
        List<TenderParticipantEntity> saved = procurement.participants(tender.getId());
        snapshot("Сохранённые участники тендера", saved);
        equal("Добавлен один участник", 1, saved.size());
        TenderParticipantEntity participant = saved.get(0);
        equal("Связь с тендером", tender.getId(), participant.getTenderId());
        equal("Сохранённая организация", organization, participant.getName());
        equal("Сохранённое предложение", proposal, participant.getProposal());
        equal("Сохранённый статус участника", TenderParticipantStatus.PARTICIPATING, participant.getStatus());
        equal("Автор предложения", manager.id(), participant.getCreatedByUserId());
        equal("Тендер продолжает сбор", TenderStatus.COLLECTING_OFFERS, procurement.tender(tender.getId()).getStatus());
    }
}
