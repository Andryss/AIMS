package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/** Общие семантические элементы складских и закупочных карточек. */
abstract class EquipmentProcurementUi {
    protected final WebDriver driver;
    protected final WebDriverWait wait;

    EquipmentProcurementUi(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        this.wait.ignoring(StaleElementReferenceException.class);
    }

    protected void ready(String id) {
        wait.until(ExpectedConditions.attributeToBe(By.id(id), "aria-busy", "false"));
    }

    protected void click(By locator) {
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
    }

    protected By button(String text) {
        return By.xpath("//button[normalize-space(.)='" + text + "']");
    }

    protected By dialogButton(String text) {
        return By.xpath("//*[@role='dialog']//button[normalize-space(.)='" + text + "']");
    }

    protected void dialog(String title) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//*[@role='dialog'][.//h2[normalize-space(.)='" + title + "']]")));
    }

    protected void dialogClosed() {
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[role='dialog']")));
    }

    protected By field(String scope, String label) {
        return By.xpath(scope + "//div[contains(concat(' ',normalize-space(@class),' '),' field ')]"
                + "[label[starts-with(normalize-space(.),'" + label + "')]]/*[self::input or self::textarea or self::select]");
    }

    protected void fill(By locator, String text) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(locator));
        input.clear();
        input.sendKeys(text);
        wait.until(ExpectedConditions.attributeToBe(locator, "value", text));
    }

    protected void select(By locator, String value) {
        new Select(wait.until(ExpectedConditions.elementToBeClickable(locator))).selectByValue(value);
    }

    protected String value(String id, String label) {
        By locator = By.xpath("//*[@id='" + id + "']//dl/div[dt[normalize-space(.)='" + label + "']]/dd");
        wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        return wait.until(browser -> {
            WebElement detail = browser.findElement(locator);
            List<WebElement> users = detail.findElements(By.cssSelector(".user-chip__login"));
            if (users.isEmpty()) {
                return detail.getText();
            }
            String login = users.get(0).getText();
            return login.startsWith("#") ? null : login;
        });
    }

    protected List<String> options(By locator) {
        WebElement control = wait.until(ExpectedConditions.elementToBeClickable(locator));
        control.click();
        List<String> result = new Select(control).getOptions().stream().map(WebElement::getText).toList();
        control.sendKeys(Keys.ESCAPE);
        return result;
    }

    protected String rowText(By link) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(link));
        return wait.until(browser -> {
            WebElement row = browser.findElement(link).findElement(By.xpath("ancestor::tr"));
            boolean resolved = row.findElements(By.cssSelector(".user-chip__login")).stream()
                    .noneMatch(user -> user.getText().startsWith("#"));
            return resolved ? row.getText() : null;
        });
    }

    /** Завершает текущую сессию штатной кнопкой профиля. */
    public void signOut() {
        click(By.cssSelector("a[href$='/profile']"));
        click(button("Выйти"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-username")));
    }
}
