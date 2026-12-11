package gov.mib.aims.e2e.ui;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.support.ParentSuite;
import gov.mib.aims.e2e.BaseE2ETest;
import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.pages.IncidentDetailsPage;
import gov.mib.aims.e2e.pages.IncidentDetailsPage.State;
import gov.mib.aims.e2e.pages.IncidentsPage;
import gov.mib.aims.e2e.pages.LoginPage;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.chrome.ChromeDriver;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.AllureTestDataWriter.text;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Ошибки загрузки данных")
@DisplayName("SRS 3.3.2. Сетевой отказ и восстановление карточки инцидента")
class IncidentServerErrorE2EInterfaceTest extends BaseE2ETest {

    @Test
    @DisplayName("SRS 3.3.2 Карточка показывает понятную сетевую ошибку и восстанавливает данные")
    void shouldRecoverIncidentAfterBlockedRequest() {
        Allure.parameter("Браузер", E2EBrowser.CHROME.toString());
        startBrowser(E2EBrowser.CHROME);
        Account operator = fixtures.account("operator", "operator");
        IncidentInput input = fixtures.incidentInput();
        long fileId = fixtures.storeFile(operator, fixtures.imagePath(), "image/png").getId();
        PreparedIncident prepared = fixtures.createIncident(operator, IncidentStatus.DRAFT,
                input, browserZone, List.of(fileId));
        snapshot("Исходные данные инцидента", prepared);
        IncidentsPage list = uiStep("Войти под оператором", () ->
                new LoginPage(driver, baseUrl()).signIn(operator));
        IncidentDetailsPage initial = uiStep("Успешно загрузить подготовленную карточку", () ->
                list.openByLocation(input.location()));
        equal("SRS 3.3.2 | Исходная карточка | ID", prepared.id(), initial::readId);
        IncidentsPage beforeFailure = uiStep("Вернуться к списку перед сетевым отказом", initial::backToList);

        String endpoint = URI.create(baseUrl()).resolve("/api/v1/incidents/" + prepared.id()).toString();
        text("Заблокированный запрос", "GET " + endpoint);
        ChromeDriver chrome = (ChromeDriver) driver;
        chrome.executeCdpCommand("Network.enable", Map.of());
        chrome.executeCdpCommand("Network.setCacheDisabled", Map.of("cacheDisabled", true));
        try {
            uiStep("Заблокировать запрос только выбранной карточки", () ->
                    chrome.executeCdpCommand("Network.setBlockedURLs", Map.of("urls", List.of(endpoint))));
            IncidentDetailsPage failed = uiStep("Открыть карточку при заблокированном запросе", () ->
                    beforeFailure.navigateByLocation(input.location()));
            String error = uiStep("Дождаться видимой ошибки загрузки", failed::readLoadError);
            assertAll("SRS 3.3.2 — карточка при сетевом отказе",
                    () -> equal("SRS 3.3.2 | Карточка | понятная ошибка",
                            "Не удалось загрузить инцидент. Проверьте соединение и повторите попытку.", error),
                    () -> equal("SRS 3.3.2 | Карточка | данные при отказе", false, failed::hasVisibleData));

            uiStep("Снять блокировку запроса", () ->
                    chrome.executeCdpCommand("Network.setBlockedURLs", Map.of("urls", List.of())));
            IncidentsPage afterFailure = uiStep("Вернуться к списку после сетевого отказа", failed::backToList);
            IncidentDetailsPage recovered = uiStep("Повторно открыть ту же карточку", () ->
                    afterFailure.openByLocation(input.location()));
            State actual = uiStep("Прочитать восстановленные данные", recovered::readState);
            snapshot("Восстановленная карточка", actual);
            assertAll("SRS 3.3.2 — карточка после восстановления",
                    () -> equal("SRS 3.3.2 | Карточка | ID", prepared.id(), actual.id()),
                    () -> equal("SRS 3.3.2 | Карточка | место", input.location(), actual.location()),
                    () -> equal("SRS 3.3.2 | Карточка | статус", IncidentStatus.DRAFT, actual.status()),
                    () -> equal("SRS 3.3.2 | Карточка | видимость ошибки", false, recovered::isLoadErrorVisible));
        } finally {
            chrome.executeCdpCommand("Network.setBlockedURLs", Map.of("urls", List.of()));
            chrome.executeCdpCommand("Network.setCacheDisabled", Map.of("cacheDisabled", false));
            chrome.executeCdpCommand("Network.disable", Map.of());
        }
    }
}
