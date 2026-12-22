package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/** Назначения в карточке инцидента и выбор сотрудников. */
public class IncidentAssignmentsPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public IncidentAssignmentsPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        this.wait.ignoring(StaleElementReferenceException.class);
    }

    public void openEquipmentRequests() {
        driver.findElement(By.id("incident-tab-equipment")).click();
        wait.until(ExpectedConditions.attributeToBe(By.cssSelector(
                "section[aria-label='Оборудование инцидента']"), "aria-busy", "false"));
    }

    public String equipmentRequestsText() {
        return driver.findElement(By.id("incident-tab-panel-equipment")).getText();
    }

    public void editResponsible() {
        wait.until(ExpectedConditions.elementToBeClickable(field("Ответственный"))).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button[aria-label='Выбрать ответственного']")));
    }

    public void editExecutors() {
        wait.until(ExpectedConditions.elementToBeClickable(field("Исполнители"))).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button[aria-label='Добавить исполнителя']")));
    }

    public void openResponsiblePicker() {
        driver.findElement(By.cssSelector("button[aria-label='Выбрать ответственного']")).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.id("user-picker-search")));
    }

    public void openExecutorPicker() {
        driver.findElement(By.cssSelector("button[aria-label='Добавить исполнителя']")).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.id("user-picker-search")));
    }

    public void search(String login) {
        WebElement search = wait.until(ExpectedConditions.elementToBeClickable(By.id("user-picker-search")));
        search.clear();
        search.sendKeys(login);
        wait.until(ExpectedConditions.visibilityOfElementLocated(user(login)));
    }

    public void select(String login) {
        wait.until(ExpectedConditions.elementToBeClickable(user(login))).click();
        wait.until(ExpectedConditions.attributeToBe(user(login), "aria-pressed", "true"));
    }

    public void confirmSelection() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".drawer__footer button"))).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("user-picker-search")));
    }

    public void saveResponsible(String login) {
        driver.findElement(By.id("incident-title")).click();
        wait.until(browser -> readResponsible().equals(login)
                && "false".equals(browser.findElement(field("Ответственный")).getDomAttribute("aria-busy"))
                && browser.findElements(By.cssSelector("button[aria-label='Выбрать ответственного']")).isEmpty());
    }

    public void saveExecutors(String login) {
        driver.findElement(By.id("incident-title")).click();
        wait.until(browser -> readExecutors().contains(login)
                && "false".equals(browser.findElement(field("Исполнители")).getDomAttribute("aria-busy"))
                && browser.findElements(By.cssSelector("button[aria-label='Добавить исполнителя']")).isEmpty());
    }

    public String readResponsible() {
        waitForUsers("Ответственный");
        return driver.findElement(field("Ответственный")).findElement(By.cssSelector(".user-chip__login")).getText();
    }

    public List<String> readExecutors() {
        waitForUsers("Исполнители");
        return driver.findElement(field("Исполнители"))
                .findElements(By.cssSelector(".user-chip__login")).stream().map(WebElement::getText).toList();
    }

    private void waitForUsers(String label) {
        wait.until(browser -> {
            WebElement current = browser.findElement(field(label));
            List<WebElement> users = current.findElements(By.cssSelector(".user-chip__login"));
            return current.isDisplayed() && !users.isEmpty()
                    && users.stream().noneMatch(user -> user.getText().isBlank() || user.getText().startsWith("#"))
                    && current.findElements(By.cssSelector("[role='status']")).isEmpty();
        });
    }

    private By field(String label) {
        return By.xpath("//dt[normalize-space()='" + label + "']/following-sibling::dd");
    }

    private By user(String login) {
        return By.xpath("//button[contains(@class,'user-picker-card')][.//span[@class='user-picker-card__login' and text()='"
                + login + "']]");
    }
}
