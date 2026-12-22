package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.AlienEditorForm;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инопланетянами")
@Story("Редактирование записи в базе знаний")
@DisplayName("UC8. Редактирование записи в базе знаний")
class KnowledgeSpeciesEditingE2ETest extends BaseE2ETest {
    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("Аналитик изменяет вид и находит обновлённые сведения")
    @Description("Аналитик уточняет название, описание и уровень угрозы существующего вида.")
    void shouldEditSeedSpeciesAndFindUpdatedDetails(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.2.2, 3.1.2.3");
        // Подготовка: используется вид из seed, БД восстанавливается после сценария.
        startBrowser(browser);
        Account analyst = fixtures.account("analyst", "analyst");
        AlienEntity seed = fixtures.alien("Слизень");
        Species original = new Species(seed.getName(), seed.getDescription(), seed.getThreatLevel());
        Species expected = new Species("Слизень кристаллический", "Уточнение ксенобиолога: люминесцентные отростки E2E", 4);
        snapshot("Исходный и обновлённый вид", java.util.Map.of("original", original, "updated", expected));
        new LoginPage(driver, baseUrl()).signIn(analyst);
        Allure.step("Выполнен вход под аналитиком (analyst)");

        // Действия: поиск существующего вида и изменение всех полей формы.
        KnowledgeBasePage knowledge = new KnowledgeBasePage(driver);
        uiStep("Перейти на вкладку «База знаний»", knowledge::open);
        uiStep("Найти существующий вид", () -> equal("Результат поиска", original,
                knowledge.search(original.name(), original.name())));
        KnowledgeSpeciesPage card = uiStep("Открыть текущую карточку вида", () -> knowledge.select(original.name()));
        equal("Текущие сведения", original, card.read());
        AlienEditorForm editor = uiStep("Открыть форму редактирования вида", card::edit);
        equal("Форма заполнена текущими сведениями", original, editor.read());
        uiStep("Изменить название, описание и уровень угрозы", () -> {
            editor.fill(expected);
            equal("Обновлённые значения в форме", expected, editor.read());
        });
        uiStep("Сохранить изменённый вид", () -> {
            editor.save();
            equal("Обновлённая карточка", expected, card.read());
        });

        // Проверки постусловий: поиск по новому названию и уникальному фрагменту описания.
        uiStep("Вернуться к списку видов", card::backToList);
        uiStep("Найти вид по новому названию", () -> equal("Поиск по названию", expected,
                knowledge.search(expected.name(), expected.name())));
        uiStep("Найти вид по новому описанию", () -> equal("Поиск по описанию", expected,
                knowledge.search("люминесцентные отростки E2E", expected.name())));
        KnowledgeSpeciesPage reopened = uiStep("Повторно открыть обновлённый вид", () -> knowledge.select(expected.name()));
        equal("Сохранённые изменения после повторного открытия", expected, reopened.read());
    }
}
