package gov.mib.aims.e2e.ui;

import gov.mib.aims.backend.support.ParentSuite;
import gov.mib.aims.e2e.BaseE2ETest;
import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import gov.mib.aims.e2e.pages.IncidentCreateForm;
import gov.mib.aims.e2e.pages.IncidentCreateForm.FieldValidation;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentDetailsPage.State;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Работа с инцидентами")
@Story("Указание полей с ошибками")
@DisplayName("SRS 3.2.4. Ошибки заполнения формы регистрации инцидента")
class IncidentFieldErrorsE2EInterfaceTest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("SRS 3.2.4 Форма указывает незаполненные поля и отсутствующее вложение")
    @Description("Отправка поочерёдно переводит фокус в каждое незаполненное обязательное поле с нативным сообщением браузера; ошибка вложения называет недостающие данные. После исправления введённые данные сохраняются.")
    void shouldIdentifyMissingFieldsAndSaveAfterCorrection(@Param("Браузер") E2EBrowser browser) {
        // Подготовка пустой формы; ожидаемые данные не зависят от сообщений локали браузера.
        startBrowser(browser);
        IncidentInput input = fixtures.incidentInput();
        snapshot("Данные для последовательного исправления формы", input);
        IncidentsPage list = uiStep("Войти под оператором", () ->
                new LoginPage(driver, baseUrl()).signIn(fixtures.account("operator", "operator")));
        IncidentCreateForm form = uiStep("Открыть пустую форму регистрации", list::openCreateForm);

        // Действие и проверка: фокус и сообщение относятся к конкретному незаполненному полю.
        checkMissingField(form, "incident-location-input", "Место");
        uiStep("Заполнить место инцидента", () -> form.setLocation(input.location()));
        checkMissingField(form, "incident-detected-at-input", "Время обнаружения");
        uiStep("Заполнить время обнаружения", () -> form.setDetectedAt(input.detectedAt()));
        checkMissingField(form, "incident-description-input", "Описание");
        uiStep("Заполнить описание", () -> form.setDescription(input.description()));

        uiStep("Отправить заполненную форму без вложения", form::submit);
        String error = uiStep("Прочитать указание на отсутствующее вложение", form::readSaveError);
        Allure.step("Проверить указание недостающих данных", () -> assertAll(
                () -> equal("SRS 3.2.4 | Вложения | понятная ошибка",
                        "Загрузите хотя бы одно вложение перед созданием инцидента", error),
                () -> equal("SRS 3.2.4 | Форма | доступна для исправления", true, form::isOpen)));

        // Исправление последней ошибки позволяет сохранить все ранее введённые данные.
        uiStep("Добавить недостающее вложение", () -> form.upload(fixtures.imagePath()));
        IncidentsPage savedList = uiStep("Сохранить исправленную форму", form::save);
        IncidentDetailsPage card = uiStep("Открыть зарегистрированный инцидент", () -> savedList.openByLocation(input.location()));
        State actual = uiStep("Прочитать сохранённые данные после исправления", card::readState);
        Allure.step("Проверить сохранность введённых данных", () -> {
            snapshot("Сохранённая карточка", actual);
            assertAll(
                    () -> equal("SRS 3.2.4 | Карточка | место", input.location(), actual.location()),
                    () -> equal("SRS 3.2.4 | Карточка | время обнаружения", input.detectedAt(), actual.detectedAt()),
                    () -> equal("SRS 3.2.4 | Карточка | описание", input.description(), actual.description()),
                    () -> equal("SRS 3.2.4 | Карточка | вложение", fixtures.imageName(), actual.attachmentName()));
        });
    }

    private void checkMissingField(IncidentCreateForm form, String fieldId, String label) {
        uiStep("Отправить форму с незаполненным полем «" + label + "»", form::submit);
        FieldValidation actual = form.readValidation(fieldId);
        Allure.step("Проверить указание ошибки поля «" + label + "»", () -> {
            snapshot("Состояние поля с ошибкой", actual);
            assertAll(
                    () -> equal("SRS 3.2.4 | Поле | подпись", label, actual.label()),
                    () -> equal("SRS 3.2.4 | Поле | пустое значение", "", actual.value()),
                    () -> equal("SRS 3.2.4 | Поле | допустимость", false, actual.valid()),
                    () -> equal("SRS 3.2.4 | Поле | отсутствует обязательное значение", true, actual.valueMissing()),
                    () -> equal("SRS 3.2.4 | Поле | фокус указывает ошибку", true, actual.focused()),
                    () -> equal("SRS 3.2.4 | Поле | сообщение браузера непустое", false, actual.message().isBlank()));
        });
    }
}
