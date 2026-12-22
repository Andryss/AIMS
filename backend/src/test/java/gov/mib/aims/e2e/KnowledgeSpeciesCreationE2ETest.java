package gov.mib.aims.e2e;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.AlienEditorForm;
import gov.mib.aims.e2e.pages.AlienPickerDrawer;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentsPage;
import gov.mib.aims.e2e.pages.KnowledgeBasePage;
import gov.mib.aims.e2e.pages.KnowledgeBasePage.Species;
import gov.mib.aims.e2e.pages.KnowledgeSpeciesPage;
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
import java.util.UUID;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инопланетянами")
@Story("Создание записи в базе знаний")
@DisplayName("UC7. Создание записи в базе знаний")
class KnowledgeSpeciesCreationE2ETest extends BaseE2ETest {
    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Аналитик создаёт вид, находит его и проверяет доступность для инцидента")
    @Description("Аналитик создаёт новый вид в базе знаний.")
    void shouldCreateSearchAndOfferSpeciesForIncident(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.2.1");
        // Подготовка: создание нового вида является действием этого прецедента.
        startBrowser(browser);
        Account analyst = fixtures.account("analyst", "analyst");
        Account operator = fixtures.account("operator", "operator");
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.READY_FOR_ANALYSIS,
                fixtures.incidentInput(), browserZone, List.of());
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Species expected = new Species("Кристаллический наблюдатель " + suffix,
                "Полупрозрачное существо с кристаллическими отростками " + suffix, 5);
        snapshot("Сведения нового вида", expected);
        new LoginPage(driver, baseUrl()).signIn(analyst);
        Allure.step("Выполнен вход под аналитиком (analyst)");

        // Действия: создание, поиск и просмотр сохранённой записи.
        KnowledgeBasePage knowledge = new KnowledgeBasePage(driver);
        uiStep("Перейти на вкладку «База знаний»", knowledge::open);
        AlienEditorForm editor = uiStep("Открыть форму «Добавить вид»", knowledge::create);
        uiStep("Заполнить название, описание и уровень угрозы", () -> {
            editor.fill(expected);
            equal("Поля содержат введённые сведения", expected, editor.read());
        });
        uiStep("Сохранить новый вид", () -> { editor.save(); knowledge.loaded(); });
        Species found = uiStep("Найти созданный вид по названию", () -> knowledge.search(expected.name(), expected.name()));
        equal("Созданный вид в таблице", expected, found);
        KnowledgeSpeciesPage card = uiStep("Открыть карточку созданного вида", () -> knowledge.select(expected.name()));
        equal("Сохранённые поля вида", expected, card.read());

        // Проверки постусловий: повторное открытие и доступность для привязки.
        uiStep("Вернуться к списку видов", card::backToList);
        uiStep("Найти вид по части названия", () -> equal("Частичный поиск", expected,
                knowledge.search("наблюдатель " + suffix, expected.name())));
        KnowledgeSpeciesPage reopened = uiStep("Повторно выбрать созданный вид", () -> knowledge.select(expected.name()));
        equal("Сведения после повторного открытия", expected, reopened.read());
        IncidentsPage incidents = uiStep("Перейти на вкладку «Инциденты»", () -> knowledge.openIncidents(baseUrl()));
        IncidentDetailsPage incident = uiStep("Выбрать подготовленный инцидент для анализа",
                () -> incidents.openByLocation(prepared.input().location()));
        AlienPickerDrawer picker = uiStep("Открыть выбор типа инопланетянина", incident::openAlienPicker);
        uiStep("Найти новый вид в панели выбора", () -> {
            picker.search(expected.name());
            equal("Новый вид доступен для привязки с полными сведениями", expected, knowledge.pickerSpecies(expected.name()));
        });
    }
}
