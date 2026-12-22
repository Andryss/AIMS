package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.model.DetentionRequestStatus;
import gov.mib.aims.e2e.DetentionE2EFixtures.DetentionInput;
import gov.mib.aims.e2e.DetentionE2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.DetentionE2EFixtures.PreparedRequest;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.DetentionDetailsPage;
import gov.mib.aims.e2e.pages.DetentionDetailsPage.HistoryEntry;
import gov.mib.aims.e2e.pages.DetentionDetailsPage.State;
import gov.mib.aims.e2e.pages.DetentionEditorForm;
import gov.mib.aims.e2e.pages.DetentionRequestsPage;
import gov.mib.aims.e2e.pages.DetentionRequestsPage.Row;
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

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertAll;

@Feature("Работа с заключениями")
@Story("Обработка заявки на тюремное заключение")
@DisplayName("UC18. Обработка заявки на тюремное заключение")
@Import(DetentionE2EFixtures.class)
class DetentionProcessingE2ETest extends BaseE2ETest {
    @Autowired
    private DetentionE2EFixtures detentions;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC18 Надзиратель уточняет данные субъекта и срок с указанием причины")
    @Description("Надзиратель уточняет описание субъекта и срок заключения, указывая причину изменения.")
    void shouldUpdateSubjectAndSentenceWithReason(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.5.2");

        // Подготовка окружения и новой заявки, созданной оперативным агентом.
        startBrowser(browser);
        Account agent = fixtures.account("agent", "agent");
        Account guard = fixtures.account("prison_guard", "admin");
        AlienEntity alien = fixtures.alien("Слизень");
        PreparedIncident incident = detentions.createActiveIncident(agent, alien);
        DetentionInput initialInput = new DetentionInput("Рон", "Задержан на вокзале", 7);
        PreparedRequest prepared = detentions.createNewRequest(agent, incident, initialInput);
        DetentionInput updatedInput = new DetentionInput("Рон", "Задержан у касс вокзала", 10);
        String reason = "Уточнён срок по заявке агента";
        snapshot("Исходная заявка для уточнения", prepared);
        new LoginPage(driver, baseUrl()).authenticate(guard);
        Allure.step("Выполнен вход под тюремным надзирателем (" + guard.login() + ")");

        // Действия: открытие новой заявки и уточнение субъекта и срока.
        DetentionRequestsPage requests = uiStep("Перейти на вкладку «Заключение»", () ->
                DetentionRequestsPage.openFromNavigation(driver));
        uiStep("Найти заявку по инциденту-основанию", () -> requests.filterByIncident(incident.id()));
        DetentionDetailsPage card = uiStep("Выбрать новую заявку на субъекта Рон", () ->
                requests.openRequest(prepared.id()));
        State initial = card.readState();
        snapshot("Исходная карточка заявки", initial);
        assertAll(
                () -> equal("Исходный статус", DetentionRequestStatus.NEW, initial.status()),
                () -> equal("Исходный субъект", initialInput.name(), initial.subject()),
                () -> equal("Исходное описание", initialInput.description(), initial.description()),
                () -> equal("Исходный срок", initialInput.days(), initial.days()),
                () -> equal("Ссылка на исходный инцидент", "/public/incidents/" + incident.id(), initial.incidentLink())
        );
        DetentionEditorForm form = uiStep("Открыть редактирование заявки", card::openEditor);
        DetentionEditorForm.State editor = form.readState();
        snapshot("Исходная форма редактирования", editor);
        assertAll(
                () -> equal("Субъект в редакторе", initialInput.name(), editor.name()),
                () -> equal("Описание в редакторе", initialInput.description(), editor.description()),
                () -> equal("Срок в редакторе", initialInput.days(), editor.days())
        );
        DetentionEditorForm.State changed = uiStep("Уточнить описание субъекта и изменить срок на 10 суток", () -> {
            form.fill(updatedInput);
            return form.readState();
        });
        equal("Появилось поле причины изменения срока", "", changed.reason());
        DetentionEditorForm.State justified = uiStep("Указать причину изменения срока", () -> {
            form.fillReason(reason);
            return form.readState();
        });
        equal("Причина в форме", reason, justified.reason());
        State saved = uiStep("Сохранить уточнённые сведения о заключении", () -> {
            form.save();
            return card.readState();
        });

        // Проверки сохранённых данных после возврата в список и повторного открытия.
        snapshot("Карточка после уточнения", saved);
        assertAll(
                () -> equal("Уточнённое описание сохранено", updatedInput.description(), saved.description()),
                () -> equal("Срок 10 суток сохранён", updatedInput.days(), saved.days()),
                () -> equal("Статус при уточнении сохранён", initial.status(), saved.status()),
                () -> equal("Автор заявки сохранён", agent.login(), saved.author()),
                () -> equal("Инцидент-основание сохранён", initial.incident(), saved.incident()),
                () -> equal("Вид сохранён", alien.getName(), saved.alien())
        );
        DetentionRequestsPage returned = uiStep("Вернуться к списку заявок", card::backToList);
        Row actualRow = returned.readRequest(prepared.id());
        equal("Уточнённый срок в списке", new Row(prepared.id(), updatedInput.name(),
                "Инцидент #" + incident.id(), "Новая", updatedInput.days(), agent.login()), actualRow);
        DetentionDetailsPage reopened = uiStep("Повторно выбрать уточнённую заявку", () ->
                returned.openRequest(prepared.id()));
        equal("Сохранённые реквизиты после повторного открытия", saved, reopened.readState());
        List<HistoryEntry> history = uiStep("Открыть историю уточнения заявки", () -> reopened.readHistory(2));
        snapshot("История уточнения заявки", history);
        assertAll(
                () -> equal("Количество записей истории", 2, history.size()),
                () -> equal("Автор исходной заявки", agent.login(), history.get(0).author()),
                () -> equal("Автор уточнения", guard.login(), history.get(1).author()),
                () -> equal("Изменение описания в истории",
                        initialInput.description() + " → " + updatedInput.description(),
                        history.get(1).changes().get("Описание субъекта")),
                () -> equal("Изменение срока в истории", "7 → 10", history.get(1).changes().get("Срок, суток")),
                () -> equal("Причина изменения срока в истории", reason, history.get(1).reason())
        );
    }

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC18 Надзиратель принимает заявку, заключает субъекта и освобождает с причиной")
    @Description("Надзиратель принимает заявку, регистрирует прибытие и досрочное освобождение субъекта.")
    void shouldCompleteCustodyLifecycle(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.5.2");

        // Подготовка окружения и новой заявки без рассмотрения и фактического заключения.
        startBrowser(browser);
        Account agent = fixtures.account("agent", "agent");
        Account guard = fixtures.account("prison_guard", "admin");
        AlienEntity alien = fixtures.alien("Слизень");
        PreparedIncident incident = detentions.createActiveIncident(agent, alien);
        DetentionInput input = new DetentionInput("Рон", "Задержан на вокзале", 7);
        PreparedRequest prepared = detentions.createNewRequest(agent, incident, input);
        String releaseReason = "Досрочное освобождение по решению уполномоченного органа";
        snapshot("Исходная заявка для полного цикла заключения", prepared);
        new LoginPage(driver, baseUrl()).authenticate(guard);
        Allure.step("Выполнен вход под тюремным надзирателем (" + guard.login() + ")");

        // Действия: принятие заявки и повторное открытие сохранённого решения.
        DetentionRequestsPage requests = uiStep("Перейти на вкладку «Заключение»", () ->
                DetentionRequestsPage.openFromNavigation(driver));
        DetentionDetailsPage card = uiStep("Открыть новую заявку для рассмотрения", () ->
                requests.openRequest(prepared.id()));
        uiStep("Принять заявку на заключение", () -> card.changeStatus(DetentionRequestStatus.ACCEPTED));
        State accepted = card.readState();
        snapshot("Заявка после принятия", accepted);
        assertAll(
                () -> equal("Статус после рассмотрения", DetentionRequestStatus.ACCEPTED, accepted.status()),
                () -> equal("Ожидание прибытия субъекта", "Ожидается прибытие", card.readAdmissionNotice()),
                () -> equal("Заявку рассмотрел надзиратель", guard.login(), accepted.reviewer()),
                () -> equal("Прибытие ещё не зарегистрировано", null, accepted.admittedAt()),
                () -> equal("Плановое освобождение ещё не рассчитано", null, accepted.plannedReleaseAt())
        );
        DetentionRequestsPage acceptedList = uiStep("Вернуться к списку после принятия", card::backToList);
        equal("Сохранённый статус в списке", "Принята", acceptedList.readRequest(prepared.id()).status());
        DetentionDetailsPage acceptedCard = uiStep("Повторно открыть принятую заявку", () ->
                acceptedList.openRequest(prepared.id()));
        equal("Сохранённое решение о принятии", accepted, acceptedCard.readState());

        // Действия: регистрация прибытия и подтверждение досрочного освобождения с причиной.
        LocalDateTime beforeAdmission = LocalDateTime.now(browserZone).truncatedTo(ChronoUnit.SECONDS);
        State custody = uiStep("Зарегистрировать прибытие субъекта под стражу", () -> {
            acceptedCard.changeStatus(DetentionRequestStatus.IN_CUSTODY);
            return acceptedCard.readState();
        });
        snapshot("Данные фактического заключения", custody);
        assertAll(
                () -> equal("Статус фактического заключения", DetentionRequestStatus.IN_CUSTODY, custody.status()),
                () -> equal("Время прибытия зарегистрировано", true, custody.admittedAt() != null
                        && !custody.admittedAt().isBefore(beforeAdmission)
                        && !custody.admittedAt().isAfter(LocalDateTime.now(browserZone))),
                () -> equal("Плановое освобождение через 7 суток", custody.admittedAt().plusDays(input.days()),
                        custody.plannedReleaseAt()),
                () -> equal("Освобождение ещё не зарегистрировано", null, custody.releasedAt())
        );
        String dialog = uiStep("Выбрать досрочное освобождение субъекта", acceptedCard::beginEarlyRelease);
        equal("Открыт диалог досрочного освобождения", "Досрочное освобождение", dialog);
        String visibleReason = uiStep("Указать основание досрочного освобождения", () ->
                acceptedCard.fillReleaseReason(releaseReason));
        equal("Причина освобождения в диалоге", releaseReason, visibleReason);
        LocalDateTime beforeRelease = LocalDateTime.now(browserZone).truncatedTo(ChronoUnit.SECONDS);
        uiStep("Подтвердить досрочное освобождение", acceptedCard::confirmEarlyRelease);
        DetentionRequestsPage releasedList = uiStep("Вернуться к списку после освобождения", acceptedCard::backToList);
        equal("Статус освобождённого субъекта в списке", "Освобождён",
                releasedList.readRequest(prepared.id()).status());
        DetentionDetailsPage releasedCard = uiStep("Повторно открыть освобождённую заявку", () ->
                releasedList.openRequest(prepared.id()));

        // Проверки сохранённых дат, неизменных данных заявки и истории всех решений.
        State released = releasedCard.readState();
        snapshot("Завершённый цикл заключения", released);
        assertAll(
                () -> equal("Финальный статус", DetentionRequestStatus.RELEASED, released.status()),
                () -> equal("Фактическое освобождение зарегистрировано", true, released.releasedAt() != null
                        && !released.releasedAt().isBefore(beforeRelease)
                        && !released.releasedAt().isAfter(LocalDateTime.now(browserZone))),
                () -> equal("Прибытие сохранено", custody.admittedAt(), released.admittedAt()),
                () -> equal("Плановое освобождение сохранено", custody.plannedReleaseAt(), released.plannedReleaseAt()),
                () -> equal("Субъект сохранён", input.name(), released.subject()),
                () -> equal("Описание сохранено", input.description(), released.description()),
                () -> equal("Назначенный срок сохранён", input.days(), released.days()),
                () -> equal("Автор заявки сохранён", agent.login(), released.author()),
                () -> equal("Рассмотревший надзиратель сохранён", guard.login(), released.reviewer()),
                () -> equal("Инцидент сохранён", "Инцидент #" + incident.id(), released.incident())
        );
        List<HistoryEntry> history = uiStep("Открыть историю полного цикла заключения", () ->
                releasedCard.readHistory(4));
        snapshot("История принятия, прибытия и освобождения", history);
        assertAll(
                () -> equal("Количество записей полного цикла", 4, history.size()),
                () -> equal("Принятие в истории", "Новая → Принята", history.get(1).changes().get("Статус")),
                () -> equal("Прибытие в истории", "Принята → Под стражей", history.get(2).changes().get("Статус")),
                () -> equal("Освобождение в истории", "Под стражей → Освобождён",
                        history.get(3).changes().get("Статус")),
                () -> equal("Авторы обработки в истории", List.of(guard.login(), guard.login(), guard.login()),
                        history.subList(1, 4).stream().map(HistoryEntry::author).toList()),
                () -> equal("Основание освобождения в истории", releaseReason, history.get(3).reason())
        );
    }
}
