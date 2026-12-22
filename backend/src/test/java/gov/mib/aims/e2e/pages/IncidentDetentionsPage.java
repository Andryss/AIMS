package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Вкладка заключения внутри карточки инцидента. */
public class IncidentDetentionsPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    /** Создаёт Page Object для вкладки текущего инцидента. */
    public IncidentDetentionsPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    /** Открывает раздел и ждёт завершения загрузки заявок. */
    public void openTab() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("incident-tab-detention"))).click();
        waitUntilLoaded();
        wait.until(ExpectedConditions.elementToBeClickable(By.id("incident-detention-create")));
    }

    /** Открывает форму с предзаполненным инцидентом и видом. */
    public DetentionEditorForm openCreateForm() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("incident-detention-create"))).click();
        return new DetentionEditorForm(driver);
    }

    /** Читает первую заявку в списке текущего инцидента после сохранения. */
    public DetentionRequestsPage.Row readFirstRequest() {
        waitUntilLoaded();
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#incident-detentions tbody tr[data-detention-id]")));
        wait.until(browser -> !browser.findElement(By.cssSelector(
                "#incident-detentions tbody tr .user-chip__login")).getText().startsWith("#"));
        return DetentionRequestsPage.readRow(driver.findElement(
                By.cssSelector("#incident-detentions tbody tr[data-detention-id]")));
    }

    /** Открывает созданную заявку по ссылке в таблице инцидента. */
    public DetentionDetailsPage openRequest(long id) {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(
                "#incident-detentions tr[data-detention-id='" + id + "'] td:first-child a"))).click();
        return new DetentionDetailsPage(driver);
    }

    private void waitUntilLoaded() {
        wait.until(ExpectedConditions.attributeToBe(By.id("incident-detentions"), "aria-busy", "false"));
    }
}
