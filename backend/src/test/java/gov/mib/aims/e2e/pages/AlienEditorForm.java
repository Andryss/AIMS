package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.pages.KnowledgeBasePage.Species;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Форма добавления и редактирования вида. */
public class AlienEditorForm {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public AlienEditorForm(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("alien-editor")));
    }

    public Species read() {
        return new Species(value("alien-name-input"), value("alien-description-input"),
                Integer.parseInt(value("alien-threat-input")));
    }

    public void fill(Species species) {
        replace("alien-name-input", species.name());
        replace("alien-description-input", species.description());
        replace("alien-threat-input", Integer.toString(species.threatLevel()));
    }

    public void save() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("alien-save"))).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("alien-editor")));
    }

    private String value(String id) { return driver.findElement(By.id(id)).getDomProperty("value"); }

    private void replace(String id, String value) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(By.id(id)));
        input.clear();
        input.sendKeys(value);
    }
}
