package gov.mib.aims.e2e.ui;

import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.support.ParentSuite;
import gov.mib.aims.e2e.BaseE2ETest;
import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import gov.mib.aims.e2e.pages.IncidentCreateForm;
import gov.mib.aims.e2e.pages.IncidentCreateForm.FieldValidation;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentsPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Работа с инцидентами")
@Story("Запрет сохранения некорректных данных")
@DisplayName("SRS 3.2.3. Валидация данных регистрации инцидента")
class IncidentInvalidDataE2EInterfaceTest extends BaseE2ETest {

    @Autowired
    private IncidentRepository incidents;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("SRS 3.2.3 Некорректное количество пострадавших блокирует сохранение")
    @Description("Отрицательное, дробное и превышающее диапазон количество не сохраняется; после исправления на ноль создаётся ровно один инцидент.")
    void shouldRejectInvalidVictimCountsBeforeSaving(@Param("Браузер") E2EBrowser browser) {
        // Подготовка полностью заполненной формы с реальным вложением.
        startBrowser(browser);
        IncidentInput input = fixtures.incidentInput();
        long initialCount = incidents.count();
        snapshot("Исходные данные регистрации", input);
        IncidentsPage list = uiStep("Войти под оператором", () ->
                new LoginPage(driver, baseUrl()).signIn(fixtures.account("operator", "operator")));
        IncidentCreateForm form = uiStep("Открыть форму регистрации", list::openCreateForm);
        uiStep("Заполнить обязательные поля", () -> form.fill(input));
        uiStep("Прикрепить изображение", () -> form.upload(fixtures.imagePath()));

        // Действие и проверка: ни одно доменно некорректное значение не создаёт запись.
        for (String invalidCount : List.of("-1", "1.5", "2147483648")) {
            uiStep("Попытаться сохранить количество пострадавших «" + invalidCount + "»", () -> {
                form.setVictimCount(invalidCount);
                form.submit();
            });
            FieldValidation actual = form.readVictimCountValidation();
            Allure.step("Проверить запрет сохранения значения «" + invalidCount + "»", () -> {
                snapshot("Состояние некорректного поля", actual);
                assertAll(
                        () -> equal("SRS 3.2.3 | Количество | значение для исправления", invalidCount, actual.value()),
                        () -> equal("SRS 3.2.3 | Количество | допустимость", false, actual.valid()),
                        () -> equal("SRS 3.2.3 | Форма | остаётся открытой", true, form::isOpen),
                        () -> equal("SRS 3.2.3 | Хранилище | новые инциденты отсутствуют", initialCount, incidents::count));
            });
        }

        // Положительный контроль: исправление данных действительно разрешает сохранение.
        uiStep("Исправить количество пострадавших на допустимый ноль", () -> form.setVictimCount("0"));
        IncidentsPage savedList = uiStep("Сохранить исправленный инцидент", form::save);
        IncidentDetailsPage card = uiStep("Открыть сохранённый инцидент", () -> savedList.openByLocation(input.location()));
        long incidentId = card.readId();
        Allure.step("Проверить единственное успешное сохранение после исправления", () -> assertAll(
                () -> equal("SRS 3.2.3 | Хранилище | создан ровно один инцидент", initialCount + 1, incidents::count),
                () -> equal("SRS 3.2.3 | Хранилище | количество пострадавших", 0,
                        fixtures.incident(incidentId).getVictimCount()),
                () -> equal("SRS 3.2.3 | Карточка | место", input.location(), card.readState().location())));
    }
}
