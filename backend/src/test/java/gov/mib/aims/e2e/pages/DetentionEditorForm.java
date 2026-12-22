package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.DetentionE2EFixtures.DetentionInput;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Форма создания и уточнения заявки, включая обязательную причину изменения срока. */
public class DetentionEditorForm {
    private final WebDriver driver;
    private final WebDriverWait wait;

    /** Наблюдаемые значения полей формы. */
    public record State(String incident, String name, String description, int days, String alienName, String reason) { }

    /** Ждёт открытия формы. */
    public DetentionEditorForm(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("detention-editor-form")));
    }

    /** Заполняет данные субъекта и срок через поля интерфейса. */
    public void fill(DetentionInput input) {
        replace("detention-editor-name", input.name());
        replace("detention-editor-description", input.description());
        replace("detention-editor-days", Integer.toString(input.days()));
    }

    /** Заполняет появившуюся при изменении срока причину. */
    public void fillReason(String reason) {
        replace("detention-editor-reason", reason);
    }

    /** Читает поля и дожидается названия унаследованного вида. */
    public State readState() {
        wait.until(browser -> !browser.findElement(By.id("detention-editor-alien-name"))
                .getText().startsWith("Вид #"));
        return new State(value("detention-editor-incident"), value("detention-editor-name"),
                value("detention-editor-description"), Integer.parseInt(value("detention-editor-days")),
                driver.findElement(By.id("detention-editor-alien-name")).getText(),
                driver.findElements(By.id("detention-editor-reason")).isEmpty()
                        ? null : value("detention-editor-reason"));
    }

    /** Сохраняет форму и ждёт её закрытия после успешного ответа сервера. */
    public void save() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("detention-editor-save"))).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("detention-editor-form")));
    }

    private void replace(String id, String value) {
        WebElement input = wait.until(ExpectedConditions.elementToBeClickable(By.id(id)));
        input.clear();
        input.sendKeys(value);
    }

    private String value(String id) {
        return driver.findElement(By.id(id)).getDomProperty("value");
    }
}
