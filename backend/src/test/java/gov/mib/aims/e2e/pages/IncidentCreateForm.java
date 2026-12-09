package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeFormatter;

/** Поля регистрации и загрузка реального изображения. */
public class IncidentCreateForm {
    private final WebDriver driver;
    private final String baseUrl;
    private final WebDriverWait wait;

    /** Создаёт Page Object формы регистрации. */
    public IncidentCreateForm(WebDriver driver, String baseUrl) {
        this.driver = driver;
        this.baseUrl = baseUrl;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    /** Заполняет обязательные поля; datetime-local получает ISO-значение независимо от локали браузера. */
    public void fill(IncidentInput input) {
        new Select(driver.findElement(By.id("incident-event-type-input"))).selectByValue(input.eventType().name());
        driver.findElement(By.id("incident-location-input")).sendKeys(input.location());
        driver.findElement(By.id("incident-description-input")).sendKeys(input.description());
        WebElement date = driver.findElement(By.id("incident-detected-at-input"));
        String detectedAt = input.detectedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        ((JavascriptExecutor) driver).executeScript("""
                const input = arguments[0];
                const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
                setValue.call(input, arguments[1]);
                input.dispatchEvent(new Event('input', { bubbles: true }));
                input.dispatchEvent(new Event('change', { bubbles: true }));
                """, date, detectedAt);
        wait.until(ExpectedConditions.domPropertyToBe(date, "value", detectedAt));
    }

    /** Выбирает файл по абсолютному пути и ждёт отображения имени. */
    public void upload(Path image) {
        driver.findElement(By.id("incident-attachment-input")).sendKeys(image.toAbsolutePath().toString());
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.id("incident-form"), image.getFileName().toString()));
    }

    /** Сохраняет форму и ожидает её закрытия после успешного ответа API. */
    public IncidentsPage save() {
        driver.findElement(By.id("incident-save")).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("incident-form")));
        return new IncidentsPage(driver, baseUrl);
    }
}
