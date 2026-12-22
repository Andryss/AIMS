package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.E2EBrowser;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Разделы аналитики, фильтры, сводки и доступная таблица значений графика. */
public class AnalyticsDashboardPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public record Inventory(int available, int issued, int total) { }
    public record TrendRow(String from, String to, int registered, int completed) { }
    public record PeriodFields(LocalDateTime from, LocalDateTime to) { }

    public AnalyticsDashboardPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(30));
    }

    public void open() {
        wait.until(ExpectedConditions.elementToBeClickable(By.linkText("Аналитика"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("analytics-from")));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("analytics-to")));
        loaded();
    }

    public String selectedDashboard() {
        return driver.findElement(By.cssSelector(".analytics-tabs [aria-selected='true']")).getText();
    }

    public void selectDashboard(String dashboard) {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("analytics-tab-" + dashboard))).click();
        wait.until(ExpectedConditions.attributeToBe(By.id("analytics-tab-" + dashboard), "aria-selected", "true"));
        loaded();
    }

    public PeriodFields period() {
        return new PeriodFields(LocalDateTime.parse(driver.findElement(By.id("analytics-from")).getDomProperty("value")),
                LocalDateTime.parse(driver.findElement(By.id("analytics-to")).getDomProperty("value")));
    }

    public void setPeriod(Instant from, Instant to, ZoneId zone) {
        setDate("analytics-from", LocalDateTime.ofInstant(from, zone));
        setDate("analytics-to", LocalDateTime.ofInstant(to, zone));
        wait.until(browser -> {
            String query = java.net.URI.create(browser.getCurrentUrl()).getRawQuery();
            Map<String, String> values = new LinkedHashMap<>();
            for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);
                values.put(pair[0], java.net.URLDecoder.decode(pair[1], java.nio.charset.StandardCharsets.UTF_8));
            }
            return from.equals(Instant.parse(values.get("from"))) && to.equals(Instant.parse(values.get("to")));
        });
        loaded();
    }

    public String stateHeading() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("analytics-state-at"))).getText();
    }

    public int count(String title) {
        return Integer.parseInt(widget(title).findElement(By.cssSelector(".analytics-value")).getText().replaceAll("\\s", ""));
    }

    public List<TrendRow> showIncidentTrendValues() {
        WebElement widget = widget("Динамика инцидентов");
        widget.findElement(By.tagName("summary")).click();
        wait.until(ExpectedConditions.visibilityOfNestedElementsLocatedBy(widget, By.cssSelector("tbody tr")));
        return widget.findElements(By.cssSelector("tbody tr")).stream().map(row -> {
            List<WebElement> cells = row.findElements(By.tagName("td"));
            return new TrendRow(cells.get(0).getText(), cells.get(1).getText(),
                    Integer.parseInt(cells.get(2).getText()), Integer.parseInt(cells.get(3).getText()));
        }).toList();
    }

    public Map<String, Inventory> inventory() {
        Map<String, Inventory> inventory = new LinkedHashMap<>();
        for (WebElement row : widget("Остатки по типам").findElements(By.cssSelector("tbody tr"))) {
            List<WebElement> cells = row.findElements(By.tagName("td"));
            inventory.put(cells.get(0).getText(), new Inventory(Integer.parseInt(cells.get(1).getText()),
                    Integer.parseInt(cells.get(2).getText()), Integer.parseInt(cells.get(3).getText())));
        }
        return inventory;
    }

    public void filterEquipment(String type) {
        new Select(wait.until(ExpectedConditions.elementToBeClickable(By.id("analytics-filter-equipmentType")))).selectByValue(type);
        wait.until(ExpectedConditions.urlContains("equipment.equipmentType=" + type));
        loaded();
    }

    public void filterIncident(long incidentId) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(By.id("analytics-filter-incidentId")));
        input.clear();
        input.sendKeys(Long.toString(incidentId));
        wait.until(ExpectedConditions.urlContains("detentions.incidentId=" + incidentId));
        loaded();
    }

    public int group(String widgetTitle, String key) {
        return Integer.parseInt(widget(widgetTitle).findElement(By.cssSelector("[data-group-key='" + key + "'] strong")).getText());
    }

    public boolean hasWidget(String title) { return widget(title).isDisplayed(); }

    private WebElement widget(String title) {
        loaded();
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".analytics-widget[aria-label='" + title + "']")));
    }

    private void loaded() {
        wait.until(browser -> !browser.findElements(By.cssSelector("#analytics-panel .analytics-widget")).isEmpty()
                && browser.findElements(By.cssSelector("#analytics-panel .analytics-widget[aria-busy='true']")).isEmpty()
                && browser.findElements(By.cssSelector("#analytics-page [role='alert']")).isEmpty());
    }

    /** Native datetime-local заполняется клавиатурой с локалью настроенного браузера. */
    private void setDate(String id, LocalDateTime value) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(By.id(id)));
        input.clear();
        E2EBrowser browser = E2EBrowser.fromDriver(driver);
        input.sendKeys(value.format(DateTimeFormatter.ofPattern(browser == E2EBrowser.FIREFOX ? "MMddyyyy" : "ddMMyyyy")));
        // max ограничивает год четырьмя цифрами: оба движка сами переходят к часам.
        input.sendKeys(value.format(DateTimeFormatter.ofPattern("HHmmssSSS")));
        wait.withMessage(() -> "Поле " + id + ": ожидалось " + value + ", получено "
                + driver.findElement(By.id(id)).getDomProperty("value")).until(web -> {
            String actual = web.findElement(By.id(id)).getDomProperty("value");
            return actual != null && !actual.isEmpty() && LocalDateTime.parse(actual).equals(value);
        });
    }
}
