package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;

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

    /** Заполняет обязательные поля через клавиатуру в настроенной локали тестового браузера. */
    public void fill(IncidentInput input) {
        new Select(driver.findElement(By.id("incident-event-type-input"))).selectByValue(input.eventType().name());
        driver.findElement(By.id("incident-location-input")).sendKeys(input.location());
        driver.findElement(By.id("incident-description-input")).sendKeys(input.description());
        WebElement date = driver.findElement(By.id("incident-detected-at-input"));
        String detectedAt = input.detectedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        E2EBrowser browser = E2EBrowser.fromDriver(driver);
        String datePattern = browser == E2EBrowser.FIREFOX ? "MMddyyyy" : "ddMMyyyy";
        date.sendKeys(input.detectedAt().format(DateTimeFormatter.ofPattern(datePattern)));
        // Firefox сам переходит к часам; в Chromium стрелка выбирает следующий сегмент даты и времени.
        if (EnumSet.of(E2EBrowser.CHROME, E2EBrowser.EDGE).contains(browser)) {
            date.sendKeys(Keys.ARROW_RIGHT);
        }
        date.sendKeys(input.detectedAt().format(DateTimeFormatter.ofPattern("HHmm")));
        wait.until(ExpectedConditions.domPropertyToBe(date, "value", detectedAt));
    }

    /** Выбирает файл по абсолютному пути и ждёт отображения имени. */
    public void upload(Path image) {
        driver.findElement(By.id("incident-attachment-input")).sendKeys(image.toAbsolutePath().toString());
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.id("incident-form"), image.getFileName().toString()));
    }

    /** Читает видимую отметку обязательности в подписи указанного поля. */
    public String requiredMarker(String fieldId) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#incident-form label[for='" + fieldId + "'] .field__required"))).getText();
    }

    /** Читает инструкции, видимые пользователю рядом со скрытым файловым input. */
    public List<String> uploadInstructions() {
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("incident-attachment-input")));
        return List.of(
                wait.until(ExpectedConditions.visibilityOfElementLocated(
                        By.cssSelector("#incident-form .file-upload__hint"))).getText(),
                wait.until(ExpectedConditions.visibilityOfElementLocated(
                        By.cssSelector("#incident-form .file-upload__subhint"))).getText());
    }

    /** Сохраняет форму и ожидает её закрытия после успешного ответа API. */
    public IncidentsPage save() {
        driver.findElement(By.id("incident-save")).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("incident-form")));
        return new IncidentsPage(driver, baseUrl);
    }
}
