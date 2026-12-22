package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.model.DetentionRequestStatus;
import gov.mib.aims.e2e.DetentionE2EFixtures.DetentionInput;
import gov.mib.aims.e2e.DetentionE2EFixtures.PreparedIncident;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.pages.DetentionDetailsPage;
import gov.mib.aims.e2e.pages.DetentionDetailsPage.HistoryEntry;
import gov.mib.aims.e2e.pages.DetentionDetailsPage.State;
import gov.mib.aims.e2e.pages.DetentionEditorForm;
import gov.mib.aims.e2e.pages.DetentionRequestsPage;
import gov.mib.aims.e2e.pages.DetentionRequestsPage.Row;
import gov.mib.aims.e2e.pages.IncidentDetentionsPage;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertAll;

@Feature("Работа с заключениями")
@Story("Создание заявки на тюремное заключение")
@DisplayName("UC17. Создание заявки на тюремное заключение")
@Import(DetentionE2EFixtures.class)
class DetentionRegistrationE2ETest extends BaseE2ETest {
    @Autowired
    private DetentionE2EFixtures detentions;

    @ParameterizedTest(name = "{displayName} — {0}")
    @MethodSource("browsers")
    @DisplayName("UC17 Агент создаёт заявку, доступную надзирателю для обработки")
    @Description("Агент создаёт заявку по инциденту и передаёт её надзирателю для рассмотрения.")
    void shouldCreateRequestAndMakeItAvailableForGuard(@Param("Браузер") E2EBrowser browser) {
        Allure.parameter("Связанные требования", "3.1.5.1");

        // Подготовка окружения, seed-пользователей и незавершённого инцидента.
        startBrowser(browser);
        Account agent = fixtures.account("agent", "agent");
        Account guard = fixtures.account("prison_guard", "admin");
        AlienEntity alien = fixtures.alien("Слизень");
        PreparedIncident prepared = detentions.createActiveIncident(agent, alien);
        DetentionInput input = new DetentionInput("Рон", "Задержан на вокзале", 7);
        snapshot("Исходный инцидент", prepared);
        snapshot("Данные создаваемой заявки", input);

        // Подготовка авторизованной сессии агента без снимков формы входа.
        IncidentsPage incidents = new LoginPage(driver, baseUrl()).signIn(agent);
        Allure.step("Выполнен вход под оперативным агентом (" + agent.login() + ")");

        // Действия: выбор инцидента и создание заявки на заключение.
        uiStep("Выбрать незавершённый инцидент в списке", () -> incidents.openByLocation(prepared.location()));
        IncidentDetentionsPage incident = new IncidentDetentionsPage(driver);
        uiStep("Открыть вкладку «Заключение» инцидента", incident::openTab);
        DetentionEditorForm form = uiStep("Открыть форму создания заявки на заключение", incident::openCreateForm);
        DetentionEditorForm.State initialForm = form.readState();
        snapshot("Предзаполненная форма заявки", initialForm);
        equal("Инцидент в форме", "Инцидент #" + prepared.id(), initialForm.incident());
        equal("Вид унаследован от инцидента", alien.getName(), initialForm.alienName());
        DetentionEditorForm.State filled = uiStep("Указать имя, описание субъекта и срок 7 суток", () -> {
            form.fill(input);
            return form.readState();
        });
        assertAll(
                () -> equal("Имя в форме", input.name(), filled.name()),
                () -> equal("Описание в форме", input.description(), filled.description()),
                () -> equal("Срок в форме", input.days(), filled.days())
        );
        Instant beforeSave = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Row createdRow = uiStep("Сохранить заявку и увидеть её первой в списке инцидента", () -> {
            form.save();
            return incident.readFirstRequest();
        });

        // Проверки созданной заявки, реквизитов и начальной истории.
        equal("Созданная заявка в списке", new Row(createdRow.id(), input.name(),
                "Инцидент #" + prepared.id(), "Новая", input.days(), agent.login()), createdRow);
        DetentionDetailsPage card = uiStep("Открыть созданную заявку из инцидента", () ->
                incident.openRequest(createdRow.id()));
        State actual = card.readState();
        snapshot("Карточка созданной заявки", actual);
        assertAll(
                () -> equal("Номер заявки", createdRow.id(), actual.id()),
                () -> equal("Статус созданной заявки", DetentionRequestStatus.NEW, actual.status()),
                () -> equal("Субъект", input.name(), actual.subject()),
                () -> equal("Описание субъекта", input.description(), actual.description()),
                () -> equal("Срок, суток", input.days(), actual.days()),
                () -> equal("Вид субъекта", alien.getName(), actual.alien()),
                () -> equal("Инцидент-основание", "Инцидент #" + prepared.id(), actual.incident()),
                () -> equal("Ссылка на инцидент", "/public/incidents/" + prepared.id(), actual.incidentLink()),
                () -> equal("Автор", agent.login(), actual.author()),
                () -> equal("Время создания соответствует сохранению", true,
                        !actual.createdAt().atZone(browserZone).toInstant().isBefore(beforeSave)
                                && !actual.createdAt().atZone(browserZone).toInstant().isAfter(Instant.now())),
                () -> equal("Заявка ещё не рассмотрена", "—", actual.reviewer()),
                () -> equal("Субъект ещё не прибыл", null, actual.admittedAt())
        );
        List<HistoryEntry> history = uiStep("Проверить начальную историю созданной заявки", () -> card.readHistory(1));
        snapshot("Начальная история заявки", history);
        assertAll(
                () -> equal("Количество записей истории", 1, history.size()),
                () -> equal("Автор создания в истории", agent.login(), history.get(0).author()),
                () -> equal("Субъект в истории", input.name(), history.get(0).changes().get("Субъект")),
                () -> equal("Срок в истории", "7", history.get(0).changes().get("Срок, суток")),
                () -> equal("Начальный статус в истории", "Новая", history.get(0).changes().get("Статус"))
        );

        // Подготовка сессии надзирателя без снимков входа и выхода.
        card.openProfile();
        card.signOut();
        new LoginPage(driver, baseUrl()).authenticate(guard);
        Allure.step("Выполнен вход под тюремным надзирателем (" + guard.login() + ")");

        // Действия: поиск созданной заявки тюремным надзирателем.
        DetentionRequestsPage requests = uiStep("Перейти на вкладку «Заключение»", () ->
                DetentionRequestsPage.openFromNavigation(driver));
        equal("Активный пользователь", guard.login(), requests.readCurrentLogin());
        uiStep("Отфильтровать заявки по инциденту-основанию", () -> requests.filterByIncident(prepared.id()));
        equal("Надзиратель видит новую заявку", createdRow, requests.readRequest(createdRow.id()));
        DetentionDetailsPage guardCard = uiStep("Открыть созданную заявку под надзирателем", () ->
                requests.openRequest(createdRow.id()));
        equal("Данные заявки доступны надзирателю", actual, guardCard.readState());
        List<String> options = uiStep("Раскрыть варианты обработки новой заявки", guardCard::openStatusOptions);

        // Проверка доступных надзирателю решений по заявке.
        snapshot("Статусы, доступные надзирателю", options);
        equal("Можно принять и отклонить заявку", true, options.containsAll(List.of("Принята", "Отклонена")));
    }
}
