package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.pages.KnowledgeBasePage.Species;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Сохранённые поля вида и переходы из его карточки. */
public class KnowledgeSpeciesPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public KnowledgeSpeciesPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    public Species read() {
        wait.until(ExpectedConditions.attributeToBe(By.id("alien-details"), "aria-busy", "false"));
        return new Species(text("alien-title"), text("alien-description"), Integer.parseInt(text("alien-threat")));
    }

    public AlienEditorForm edit() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button[aria-label='Редактировать вид']"))).click();
        return new AlienEditorForm(driver);
    }

    public void backToList() {
        wait.until(ExpectedConditions.elementToBeClickable(By.linkText("← К списку"))).click();
        new KnowledgeBasePage(driver).loaded();
    }

    private String text(String id) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.id(id))).getText();
    }
}
