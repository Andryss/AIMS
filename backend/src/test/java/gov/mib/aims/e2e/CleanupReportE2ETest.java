package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.CleanupReportEntity;
import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.CleanupReportRepository;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.CleanupReportPage;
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
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Очистка последствий")
@Story("Создание отчёта об очистке")
@DisplayName("UC4. Создание отчёта об очистке")
class CleanupReportE2ETest extends BaseE2ETest {
    @Autowired
    private CleanupReportRepository reports;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC4 Специалист прикрепляет отчёт и завершает очистку")
    @Description("Специалист описывает очистку, прикладывает материалы и завершает работы по прикрытию.")
    void shouldSaveCleanupReportAndCompleteCleanup(@Param("Браузер") E2EBrowser browser) {
        // Подготовка данных и авторизованной сессии.
        Allure.parameter("Связанные требования", "3.1.6.1, 3.1.6.2");
        startBrowser(browser);
        Account agent = fixtures.account("agent", "agent");
        Account cleaner = fixtures.account("cleaner", "cleaner");
        PreparedIncident prepared = fixtures.createIncident(fixtures.account("operator", "operator"), IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        fixtures.completeAnalysis(prepared.id(), fixtures.account("analyst", "analyst"), fixtures.alien("Слизень"));
        fixtures.prepareOperation(prepared.id(), agent, fixtures.account("agent2", "agent2"), IncidentStatus.EXECUTING);
        String description = "Следы контакта удалены, свидетели нейрализованы, территория восстановлена";
        snapshot("Исходный инцидент для очистки", fixtures.incident(prepared.id()));
        new LoginPage(driver, baseUrl()).authenticate(cleaner);
        Allure.step("Выполнен вход под специалистом по прикрытию (" + cleaner.login() + ")");

        // Действия: очистка и создание отчёта.
        IncidentDetailsPage card = new IncidentDetailsPage(driver, baseUrl());
        CleanupReportPage cleanup = new CleanupReportPage(driver);
        uiStep("Открыть инцидент для очистки", () -> card.open(prepared.id()));
        uiStep("Начать подготовку очистки", () -> cleanup.changeStatus(CleanupStatus.PREPARATION));
        uiStep("Начать выполнение очистки", () -> cleanup.changeStatus(CleanupStatus.EXECUTION));
        uiStep("Открыть форму отчёта об очистке", cleanup::openCreate);
        uiStep("Описать выполненные работы и устранённые последствия", () -> cleanup.fillDescription(description));
        uiStep("Прикрепить фотографию после очистки", () -> cleanup.upload(fixtures.imagePath()));
        uiStep("Сохранить отчёт об очистке", cleanup::save);
        uiStep("Завершить очистку", () -> cleanup.changeStatus(CleanupStatus.COMPLETED));

        // Проверки повторного открытия отчёта, вложения, автора и истории.
        uiStep("Повторно открыть инцидент с завершённой очисткой", () -> card.open(prepared.id()));
        equal("Статус очистки в карточке", "Завершена", cleanup.readStatus());
        uiStep("Открыть сохранённый отчёт", cleanup::openSaved);
        equal("Описание отчёта в интерфейсе", description, cleanup.description());
        equal("Имя вложения в отчёте", fixtures.imageName(), cleanup.attachmentName());
        CleanupReportEntity actual = reports.findByIncidentId(prepared.id()).orElseThrow();
        snapshot("Сохранённый отчёт", actual);
        equal("Автор отчёта", cleaner.id(), actual.getCreatedByUserId());
        equal("Описание сохранено", description, actual.getDescription());
        equal("Количество приложенных файлов", 1, actual.getAttachmentFileIds().size());
        equal("Отчёт связан с инцидентом", actual.getId(), fixtures.incident(prepared.id()).getCleanupReportId());
        equal("Очистка сохранена как завершённая", CleanupStatus.COMPLETED, fixtures.incident(prepared.id()).getCleanupStatus());
        uiStep("Закрыть отчёт и вернуться к карточке", cleanup::close);
        List<IncidentDetailsPage.HistoryEntry> history = uiStep("Открыть историю очистки", () -> card.readHistory(7));
        snapshot("История очистки", history);
        equal("Автор завершения очистки", cleaner.login(), history.get(6).author());
        equal("Последний переход очистки", "Выполнение → Завершена", history.get(6).changes().get("Статус очистки"));
    }
}
