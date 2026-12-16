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
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.bidi.module.Network;
import org.openqa.selenium.bidi.network.AddInterceptParameters;
import org.openqa.selenium.bidi.network.CacheBehavior;
import org.openqa.selenium.bidi.network.InterceptPhase;

import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.AllureTestDataWriter.text;
import static org.junit.jupiter.api.Assertions.assertAll;

@Tag("e2e-interface")
@ParentSuite("Тестирование интерфейса")
@Feature("Работа с инцидентами")
@Story("Ошибка загрузки карточки инцидента")
@DisplayName("SRS 3.3.2. Сетевой отказ и восстановление карточки инцидента")
class IncidentServerErrorE2EInterfaceTest extends BaseE2ETest {

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("SRS 3.3.2 Карточка показывает понятную сетевую ошибку и восстанавливает данные")
    @Description("Ошибка запроса выбранной карточки видима пользователю; повторное открытие восстанавливает данные.")
    void shouldRecoverIncidentAfterBlockedRequest(@Param("Браузер") E2EBrowser browser) {
        // Подготовка окружения и исходного состояния инцидента.
        startBrowser(browser);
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
        // Действие: сетевая блокировка через общий для браузеров WebDriver BiDi.
        try (Network network = new Network(driver)) {
            AtomicInteger blockedRequests = new AtomicInteger();
            network.onBeforeRequestSent(event -> {
                if (event.isBlocked()) {
                    blockedRequests.incrementAndGet();
                    network.failRequest(event.getRequest().getRequestId());
                }
            });
            String intercept = uiStep("Заблокировать запрос только выбранной карточки", () ->
                    network.addIntercept(new AddInterceptParameters(InterceptPhase.BEFORE_REQUEST_SENT)
                            .urlStringPattern(endpoint)));
            IncidentDetailsPage failed;
            try {
                network.setCacheBehavior(CacheBehavior.BYPASS);
                failed = uiStep("Открыть карточку при заблокированном запросе", () ->
                        beforeFailure.navigateByLocation(input.location()));
                String error = uiStep("Дождаться видимой ошибки загрузки", failed::readLoadError);

                // Проверка ошибки и фактического перехвата запроса карточки.
                Allure.step("Проверить карточку при сетевом отказе", () -> assertAll(
                        () -> equal("SRS 3.3.2 | Карточка | запрос заблокирован", true, blockedRequests.get() > 0),
                        () -> equal("SRS 3.3.2 | Карточка | понятная ошибка",
                                "Не удалось загрузить инцидент. Проверьте соединение и повторите попытку.", error),
                        () -> equal("SRS 3.3.2 | Карточка | данные при отказе", false, failed::hasVisibleData)));
            } finally {
                uiStep("Снять блокировку запроса", () -> network.removeIntercept(intercept));
                network.setCacheBehavior(CacheBehavior.DEFAULT);
            }

            // Действие: повторное открытие той же карточки после восстановления сети.
            IncidentsPage afterFailure = uiStep("Вернуться к списку после сетевого отказа", failed::backToList);
            IncidentDetailsPage recovered = uiStep("Повторно открыть ту же карточку", () ->
                    afterFailure.openByLocation(input.location()));
            State actual = uiStep("Прочитать восстановленные данные", recovered::readState);
            snapshot("Восстановленная карточка", actual);
            // Проверка восстановленных данных и отсутствия ошибки.
            Allure.step("Проверить карточку после восстановления", () -> assertAll(
                    () -> equal("SRS 3.3.2 | Карточка | ID", prepared.id(), actual.id()),
                    () -> equal("SRS 3.3.2 | Карточка | место", input.location(), actual.location()),
                    () -> equal("SRS 3.3.2 | Карточка | статус", IncidentStatus.DRAFT, actual.status()),
                    () -> equal("SRS 3.3.2 | Карточка | видимость ошибки", false, recovered::isLoadErrorVisible)));
        }
    }
}
