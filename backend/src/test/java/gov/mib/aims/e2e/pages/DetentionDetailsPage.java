package gov.mib.aims.e2e.pages;

import gov.mib.aims.backend.model.DetentionRequestStatus;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Карточка заключения, её обработка и видимая история изменений. */
public class DetentionDetailsPage {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm:ss");
    private final WebDriver driver;
    private final WebDriverWait wait;

    /** Снимок видимых реквизитов и дат заявки в часовом поясе браузера. */
    public record State(long id, DetentionRequestStatus status, String subject, String description, int days,
                        String alien, String incident, String incidentLink, String author, String reviewer,
                        LocalDateTime createdAt, LocalDateTime admittedAt,
                        LocalDateTime plannedReleaseAt, LocalDateTime releasedAt) { }

    /** Запись истории с автором, изменёнными значениями и причиной. */
    public record HistoryEntry(String author, Map<String, String> changes, String reason) { }

    /** Ждёт загрузки карточки и логинов пользователей. */
    public DetentionDetailsPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        waitUntilLoaded();
    }

    /** Читает полные реквизиты карточки после завершения запросов связанных имён. */
    public State readState() {
        waitUntilLoaded();
        wait.until(browser -> !text("detention-alien").startsWith("Вид #"));
        String title = text("detention-title");
        WebElement incident = driver.findElement(By.cssSelector("#detention-incident a"));
        return new State(Long.parseLong(title.substring(title.lastIndexOf('#') + 1)), readStatus(),
                text("detention-subject"), text("detention-description"), Integer.parseInt(text("detention-days")),
                text("detention-alien"), incident.getText(), incident.getDomAttribute("href"),
                text("detention-author"), text("detention-reviewer"), date("detention-created"),
                date("detention-admitted"), date("detention-planned-release"), date("detention-released"));
    }

    /** Читает текущий статус как значение select или финального статусного чипа. */
    public DetentionRequestStatus readStatus() {
        List<WebElement> selects = driver.findElements(By.cssSelector("#detention-status select"));
        if (!selects.isEmpty()) {
            return DetentionRequestStatus.valueOf(new Select(selects.get(0))
                    .getFirstSelectedOption().getDomProperty("value"));
        }
        return switch (driver.findElement(By.cssSelector("#detention-status .status-chip")).getText()) {
            case "Новая" -> DetentionRequestStatus.NEW;
            case "Принята" -> DetentionRequestStatus.ACCEPTED;
            case "Под стражей" -> DetentionRequestStatus.IN_CUSTODY;
            case "Освобождён" -> DetentionRequestStatus.RELEASED;
            case "Отклонена" -> DetentionRequestStatus.REJECTED;
            case "Отменена" -> DetentionRequestStatus.CANCELLED;
            default -> throw new IllegalStateException("Неизвестный статус заявки");
        };
    }

    /** Раскрывает доступные статусы и читает подписи разрешённых переходов. */
    public List<String> openStatusOptions() {
        WebElement select = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("#detention-status select")));
        select.click();
        return new Select(select).getOptions().stream().map(WebElement::getText).toList();
    }

    /** Читает пояснение об ожидании прибытия для принятой заявки. */
    public String readAdmissionNotice() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#detention-status .text-muted"))).getText();
    }

    /** Открывает редактор текущей заявки. */
    public DetentionEditorForm openEditor() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("detention-edit"))).click();
        return new DetentionEditorForm(driver);
    }

    /** Выбирает статус с немедленным сохранением и ждёт завершения серверной операции. */
    public void changeStatus(DetentionRequestStatus status) {
        WebElement previousSelect = selectStatus(status);
        // После ответа сервера key={request.status} заменяет весь компонент вместе с option.
        wait.until(ExpectedConditions.stalenessOf(previousSelect));
        waitForStatus(status);
    }

    /** Выбирает досрочное освобождение и ждёт диалога обязательной причины. */
    public String beginEarlyRelease() {
        selectStatus(DetentionRequestStatus.RELEASED);
        return wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[role='dialog'] h2"))).getText();
    }

    /** Заполняет причину досрочного освобождения и возвращает видимое значение. */
    public String fillReleaseReason(String reason) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[role='dialog'] textarea")));
        input.sendKeys(reason);
        return input.getDomProperty("value");
    }

    /** Подтверждает досрочное освобождение и ждёт финального статуса. */
    public void confirmEarlyRelease() {
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[role='dialog'] button[type='submit']"))).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[role='dialog']")));
        waitForStatus(DetentionRequestStatus.RELEASED);
    }

    /** Возвращается к списку с сохранёнными фильтрами. */
    public DetentionRequestsPage backToList() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(
                "#detention-details .card__actions a[href^='/public/detention-requests']"))).click();
        return new DetentionRequestsPage(driver);
    }

    /** Читает видимую историю после загрузки ожидаемого количества записей и логинов авторов. */
    public List<HistoryEntry> readHistory(int expectedEntries) {
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("#detention-details [role='tab']"))).click();
        wait.until(ExpectedConditions.attributeToBe(By.id("detention-history"), "aria-busy", "false"));
        wait.until(browser -> browser.findElements(By.cssSelector(
                "#detention-history .history-timeline__item")).size() >= expectedEntries);
        wait.until(browser -> browser.findElements(By.cssSelector("#detention-history .user-chip__login"))
                .stream().noneMatch(user -> user.getText().startsWith("#")));
        return driver.findElements(By.cssSelector("#detention-history .history-timeline__item"))
                .stream().map(item -> {
                    Map<String, String> changes = new LinkedHashMap<>();
                    for (WebElement row : item.findElements(By.cssSelector(".history-diff__row"))) {
                        String label = row.findElement(By.cssSelector(".history-diff__label"))
                                .getText().replace(":", "");
                        String value = row.findElement(By.cssSelector(".text-pre-wrap"))
                                .getText().replaceAll("\\s+", " ");
                        changes.put(label, value);
                    }
                    List<WebElement> comments = item.findElements(By.cssSelector(".detention-history-comment"));
                    return new HistoryEntry(item.findElement(By.cssSelector(
                            ".history-timeline__header .user-chip__login")).getText(), changes,
                            comments.isEmpty() ? null : comments.get(0).getText());
                }).toList();
    }

    /** Открывает профиль для штатного завершения сессии агента. */
    public void openProfile() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".app-header__profile"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".profile__actions")));
    }

    /** Завершает текущую сессию штатной кнопкой профиля. */
    public void signOut() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".profile__actions button"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-username")));
    }

    private void waitUntilLoaded() {
        wait.until(ExpectedConditions.attributeToBe(By.id("detention-details"), "aria-busy", "false"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("detention-subject")));
        wait.until(browser -> browser.findElements(By.cssSelector(
                "#detention-author .user-chip__login, #detention-reviewer .user-chip__login"))
                .stream().noneMatch(user -> user.getText().startsWith("#")));
    }

    private WebElement selectStatus(DetentionRequestStatus status) {
        WebElement select = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("#detention-status select")));
        new Select(select).selectByValue(status.name());
        return select;
    }

    private void waitForStatus(DetentionRequestStatus status) {
        wait.until(browser -> readStatus() == status && browser.findElements(
                By.cssSelector("#detention-status .is-loading")).isEmpty());
        waitUntilLoaded();
    }

    private String text(String id) {
        return driver.findElement(By.id(id)).getText();
    }

    private LocalDateTime date(String id) {
        String value = text(id).replace('\u00a0', ' ');
        return "—".equals(value) ? null : LocalDateTime.parse(value, DATE);
    }
}
