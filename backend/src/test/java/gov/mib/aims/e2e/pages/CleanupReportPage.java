package gov.mib.aims.e2e.pages;

import gov.mib.aims.backend.model.CleanupStatus;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Path;
import java.time.Duration;

/** Форма отчёта и состояние очистки в карточке инцидента. */
public class CleanupReportPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public CleanupReportPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    public void changeStatus(CleanupStatus status) {
        By select = By.cssSelector("select[aria-label^='Статус очистки инцидента']");
        new Select(wait.until(ExpectedConditions.elementToBeClickable(select))).selectByValue(status.name());
        wait.until(browser -> {
            if (status == CleanupStatus.COMPLETED) {
                return browser.findElements(select).isEmpty() && readStatus().equals("Завершена");
            }
            WebElement current = browser.findElement(select);
            return status.name().equals(current.getDomProperty("value")) && current.isEnabled();
        });
    }

    public String readStatus() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath(
                "//dt[text()='Статус очистки']/following-sibling::dd"))).getText();
    }

    public void openCreate() {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='Прикрепить отчёт']"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".drawer textarea")));
    }

    public void fillDescription(String description) {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".drawer textarea"))).sendKeys(description);
    }

    public void upload(Path image) {
        driver.findElement(By.cssSelector(".drawer input[type='file']")).sendKeys(image.toString());
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector(".drawer"), image.getFileName().toString()));
    }

    public void save() {
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".drawer button[type='submit']"))).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector(".drawer textarea")));
        wait.until(ExpectedConditions.elementToBeClickable(reportButton()));
    }

    public void openSaved() {
        wait.until(ExpectedConditions.elementToBeClickable(reportButton())).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".cleanup-report-view__description")));
        wait.until(browser -> browser.findElements(By.cssSelector(".drawer .attachment-card__name")).stream()
                .anyMatch(item -> !item.getText().startsWith("Вложение №")));
    }

    public String description() {
        return driver.findElement(By.cssSelector(".cleanup-report-view__description")).getText();
    }

    public String attachmentName() {
        return driver.findElement(By.cssSelector(".drawer .attachment-card__name")).getText();
    }

    public void close() {
        driver.findElement(By.xpath("//div[contains(@class,'cleanup-report-view')]//button[normalize-space()='Закрыть']")).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector(".cleanup-report-view")));
    }

    private By reportButton() {
        return By.xpath("//dt[text()='Отчёт об очистке']/following-sibling::dd/button[normalize-space()='Открыть']");
    }
}
