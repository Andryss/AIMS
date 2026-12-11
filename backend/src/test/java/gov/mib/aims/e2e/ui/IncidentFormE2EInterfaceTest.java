package gov.mib.aims.e2e.ui;

import gov.mib.aims.backend.support.ParentSuite;
import gov.mib.aims.e2e.BaseE2ETest;
import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.pages.IncidentCreateForm;
import gov.mib.aims.e2e.pages.IncidentsPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Подсказки интерфейса")
@DisplayName("SRS 3.2.2. Подсказки формы регистрации инцидента")
class IncidentFormE2EInterfaceTest extends BaseE2ETest {

    @Test
    @DisplayName("SRS 3.2.2 Обязательность полей и инструкции видны до отправки формы")
    void shouldShowRequiredMarkersAndInstructionsBeforeSubmit() {
        Allure.parameter("Браузер", E2EBrowser.CHROME.toString());
        startBrowser(E2EBrowser.CHROME);
        IncidentsPage list = uiStep("Войти под оператором", () ->
                new LoginPage(driver, baseUrl()).signIn(fixtures.account("operator", "operator")));
        IncidentCreateForm form = uiStep("Открыть форму регистрации без заполнения и отправки", list::openCreateForm);

        assertAll("SRS 3.2.2 — форма регистрации инцидента",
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
                        form::uploadInstructions));
    }
}
