package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.entity.StoredFileEntity;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentAutomatedAnalysis;
import gov.mib.aims.e2e.pages.IncidentAutomatedAnalysis.Classification;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инцидентами")
@Story("Автоматическая классификация инопланетянина")
@DisplayName("UC19. Автоматическая классификация инопланетянина")
@Import(KnowledgeAnalysisFixtures.class)
class IncidentAutomatedClassificationE2ETest extends BaseE2ETest {
    @Autowired
    private KnowledgeAnalysisFixtures analysisFixtures;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Аналитик распознаёт Удильщика по фотографии и принимает предложение")
    @Description("Аналитик распознаёт вид по фотографии и принимает предложение системы.")
    void shouldRecognizeRealImageAcceptSpeciesAndRecordHistory(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.1.6");
        // Подготовка: исходное изображение, вид модели и инцидент без выбранного вида.
        startBrowser(browser);
        Account operator = fixtures.account("operator", "operator");
        Account analyst = fixtures.account("analyst", "analyst");
        AlienEntity alien = analysisFixtures.classificationAlien();
        StoredFileEntity image = fixtures.storeFile(operator, analysisFixtures.classificationImage(), "image/png");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of(image.getId()));
        snapshot("Исходный инцидент для распознавания", prepared);
        snapshot("Эталон классификации", java.util.Map.of("image", "source-01.png", "key", "starfield_angler",
                "species", alien.getName(), "confidencePercent", "96,1%"));
        IncidentsPage incidents = new LoginPage(driver, baseUrl()).signIn(analyst);
        Allure.step("Выполнен вход под аналитиком (analyst)");

        // Действия: выбрать инцидент и вызвать настоящую модель через интерфейс.
        IncidentDetailsPage card = uiStep("Выбрать инцидент с фотографией для анализа", () -> incidents.openByLocation(prepared.input().location()));
        equal("Исходный вид не выбран", null, card.readState().alienName());
        IncidentAutomatedAnalysis analysis = new IncidentAutomatedAnalysis(driver);
        equal("Выбор вида доступен", true, analysis.speciesPickerAvailable());
        Classification proposal = uiStep("Распознать вид по фотографии source-01.png", analysis::recognize);
        equal("Предложен вид с эталонной уверенностью и действиями", new Classification("Удильщик", "96,1%", true, true), proposal);
        uiStep("Принять распознанный вид", analysis::acceptClassification);
        equal("Принятый вид в карточке", alien.getName(), card.readAlienName());

        // Проверки постусловий: повторное открытие и запись с автором и временем.
        IncidentsPage list = uiStep("Вернуться к списку инцидентов", card::backToList);
        IncidentDetailsPage reopened = uiStep("Повторно выбрать инцидент", () -> list.openByLocation(prepared.input().location()));
        equal("Вид сохранён после повторного открытия", alien.getName(), reopened.readAlienName());
        List<HistoryEntry> history = uiStep("Открыть историю классификации", () -> reopened.readHistory(2));
        snapshot("История после принятия вида", history);
        HistoryEntry change = history.stream().filter(entry -> entry.changes().containsKey("Тип инопланетянина"))
                .filter(entry -> entry.author().equals(analyst.login())).findFirst().orElseThrow();
        equal("Автор классификации", analyst.login(), change.author());
        equal("История содержит переход к распознанному виду", "— → Удильщик (#" + alien.getId() + ")", change.changes().get("Тип инопланетянина"));
        equal("Время изменения отображается", true, change.heading().matches("(?s).*\\d{2}\\.\\d{2}\\.\\d{4}.*\\d{2}:\\d{2}.*"));
    }
}
