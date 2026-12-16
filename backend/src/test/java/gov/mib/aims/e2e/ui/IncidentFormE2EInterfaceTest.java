package gov.mib.aims.e2e.ui;

import gov.mib.aims.backend.support.ParentSuite;
import gov.mib.aims.e2e.BaseE2ETest;
import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.pages.IncidentCreateForm;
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

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Работа с инцидентами")
@Story("Подсказки формы регистрации инцидента")
@DisplayName("SRS 3.2.2. Подсказки формы регистрации инцидента")
class IncidentFormE2EInterfaceTest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("SRS 3.2.2 Обязательность полей и инструкции видны до отправки формы")
    @Description("Оператор видит обязательность полей и инструкции загрузки до отправки формы.")
    void shouldShowRequiredMarkersAndInstructionsBeforeSubmit(@Param("Браузер") E2EBrowser browser) {
        // Подготовка окружения и авторизованной сессии.
        startBrowser(browser);
        IncidentsPage list = uiStep("Войти под оператором", () ->
                new LoginPage(driver, baseUrl()).signIn(fixtures.account("operator", "operator")));
        // Действие: открытие формы без заполнения и отправки.
        IncidentCreateForm form = uiStep("Открыть форму регистрации без заполнения и отправки", list::openCreateForm);

        // Проверка видимых обозначений и инструкций.
        Allure.step("Проверить подсказки формы регистрации", () -> assertAll("SRS 3.2.2 — форма регистрации инцидента",
                () -> equal("SRS 3.2.2 | Тип события | отметка обязательности", "*",
                        () -> form.requiredMarker("incident-event-type-input")),
                () -> equal("SRS 3.2.2 | Место | отметка обязательности", "*",
                        () -> form.requiredMarker("incident-location-input")),
                () -> equal("SRS 3.2.2 | Время обнаружения | отметка обязательности", "*",
                        () -> form.requiredMarker("incident-detected-at-input")),
                () -> equal("SRS 3.2.2 | Описание | отметка обязательности", "*",
                        () -> form.requiredMarker("incident-description-input")),
                () -> equal("SRS 3.2.2 | Вложения | видимые инструкции", List.of(
                        "Перетащите файлы сюда или нажмите для выбора", "Можно выбрать несколько файлов"),
                        form::uploadInstructions)));
    }
}
