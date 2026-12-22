package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Настоящие серверные предложения классификации и угрозы, принятие и чтение результата. */
public class IncidentAutomatedAnalysis {
    private final WebDriver driver;
    private final WebDriverWait wait;
    public record ThreatContext(String eventType, String victimCount, int threatLevel, boolean speciesLinked) { }
    public record Classification(String species, String confidence, boolean acceptAvailable, boolean rejectAvailable) { }

    public IncidentAutomatedAnalysis(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(45));
    }

    public Classification recognize() {
        click("incident-classify");
        WebElement result = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("incident-classification-result")));
        return new Classification(result.findElement(By.tagName("strong")).getText(),
                driver.findElement(By.id("incident-classification-confidence")).getText(),
                driver.findElement(By.id("incident-classification-accept")).isEnabled(),
                result.findElements(By.tagName("button")).stream().anyMatch(button -> button.getText().equals("Отклонить") && button.isEnabled()));
    }

    public void acceptClassification() {
        click("incident-classification-accept");
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("incident-classification-result")));
        wait.until(ExpectedConditions.textToBe(By.id("incident-alien-select"), "Изменить вид"));
    }

    public boolean speciesPickerAvailable() {
        return wait.until(ExpectedConditions.elementToBeClickable(By.id("incident-alien-select"))).isEnabled();
    }

    public ThreatContext threatContext() {
        return new ThreatContext(driver.findElement(By.id("incident-event-type")).getText(),
                driver.findElement(By.xpath("//dt[.='Количество пострадавших']/following-sibling::dd")).getText(),
                savedThreat(), !driver.findElements(By.cssSelector("#incident-alien strong")).isEmpty());
    }

    public int calculateThreat() {
        click("incident-threat-calculate");
        return Integer.parseInt(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("incident-threat-proposal"))).getText());
    }

    public Map<String, String> reasons() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button[aria-label='Показать причины оценки']"))).click();
        WebElement tooltip = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".threat-calculation-popover")));
        Map<String, String> reasons = new LinkedHashMap<>();
        for (WebElement row : tooltip.findElements(By.cssSelector("dl > div"))) {
            reasons.put(row.findElement(By.tagName("dt")).getText(), row.findElement(By.tagName("dd")).getText());
        }
        // Закрытие обычным UI-кликом предотвращает перекрытие кнопки принятия.
        driver.findElement(By.cssSelector("button[aria-label='Показать причины оценки']")).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector(".threat-calculation-popover")));
        return reasons;
    }

    public void acceptThreat(int expected) {
        click("incident-threat-accept");
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("incident-threat-result")));
        wait.until(ExpectedConditions.textToBe(By.id("incident-threat-saved"), Integer.toString(expected)));
    }

    public int savedThreat() {
        return Integer.parseInt(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("incident-threat-saved"))).getText());
    }

    private void click(String id) { wait.until(ExpectedConditions.elementToBeClickable(By.id(id))).click(); }
}
