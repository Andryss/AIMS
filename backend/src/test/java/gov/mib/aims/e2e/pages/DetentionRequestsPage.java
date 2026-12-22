package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/** Список заявок надзирателя с фильтром инцидента и переходом в карточку. */
public class DetentionRequestsPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    /** Видимые значения строки заявки. */
    public record Row(long id, String subject, String incident, String status, int days, String author) { }

    /** Ждёт загрузки списка заявок. */
    public DetentionRequestsPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        waitUntilLoaded();
    }

    /** Переходит в раздел через меню приложения. */
    public static DetentionRequestsPage openFromNavigation(WebDriver driver) {
        new WebDriverWait(driver, Duration.ofSeconds(15)).until(ExpectedConditions.elementToBeClickable(
                By.cssSelector(".app-header__nav a[href='/public/detention-requests']"))).click();
        return new DetentionRequestsPage(driver);
    }

    /** Указывает инцидент в фильтре и ждёт применения его значения к адресу и результатам. */
    public void filterByIncident(long incidentId) {
        WebElement filter = wait.until(ExpectedConditions.elementToBeClickable(By.id("detention-filter-incident")));
        filter.clear();
        filter.sendKeys(Long.toString(incidentId));
        wait.until(ExpectedConditions.urlContains("incidentId=" + incidentId));
        waitUntilLoaded();
        wait.until(browser -> browser.findElements(By.cssSelector("#detention-requests-page tbody tr"))
                .stream().allMatch(row -> row.findElements(By.tagName("td")).get(2)
                        .getText().equals("Инцидент #" + incidentId)));
    }

    /** Читает строку по номеру с разрешённым логином автора. */
    public Row readRequest(long id) {
        By row = By.cssSelector("#detention-requests-page tr[data-detention-id='" + id + "']");
        waitUntilLoaded();
        wait.until(ExpectedConditions.visibilityOfElementLocated(row));
        wait.until(browser -> !browser.findElement(row).findElement(By.cssSelector(".user-chip__login"))
                .getText().startsWith("#"));
        return readRow(driver.findElement(row));
    }

    /** Открывает заявку по ссылке в таблице. */
    public DetentionDetailsPage openRequest(long id) {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(
                "#detention-requests-page tr[data-detention-id='" + id + "'] td:first-child a"))).click();
        return new DetentionDetailsPage(driver);
    }

    /** Возвращает логин активного пользователя из шапки. */
    public String readCurrentLogin() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector(".app-header__profile > span"))).getText();
    }

    /** Преобразует ячейки общей таблицы заявок в наблюдаемые данные. */
    static Row readRow(WebElement row) {
        List<WebElement> cells = row.findElements(By.tagName("td"));
        return new Row(Long.parseLong(row.getDomAttribute("data-detention-id")), cells.get(1).getText(),
                cells.get(2).getText(), cells.get(3).getText(), Integer.parseInt(cells.get(4).getText()),
                cells.get(5).getText());
    }

    private void waitUntilLoaded() {
        wait.until(ExpectedConditions.attributeToBe(By.id("detention-requests-page"), "aria-busy", "false"));
    }
}
