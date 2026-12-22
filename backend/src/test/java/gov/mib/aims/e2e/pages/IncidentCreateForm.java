package gov.mib.aims.e2e.pages;

import gov.mib.aims.e2e.E2EBrowser;
import gov.mib.aims.e2e.E2EFixtures.IncidentInput;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Поля регистрации и загрузка реального изображения. */
public class IncidentCreateForm {
    private static final By VICTIM_COUNT = By.cssSelector("#incident-form input[type='number']");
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
        setLocation(input.location());
        setDescription(input.description());
        setDetectedAt(input.detectedAt());
    }

    /** Указывает место через видимое поле формы. */
    public void setLocation(String location) {
        replaceText(By.id("incident-location-input"), location);
    }

    /** Указывает описание через видимое поле формы. */
    public void setDescription(String description) {
        replaceText(By.id("incident-description-input"), description);
    }

    /** Заполняет дату и время в локали тестового браузера. */
    public void setDetectedAt(LocalDateTime value) {
        WebElement date = driver.findElement(By.id("incident-detected-at-input"));
        String detectedAt = value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        E2EBrowser browser = E2EBrowser.fromDriver(driver);
        String datePattern = browser == E2EBrowser.FIREFOX ? "MMddyyyy" : "ddMMyyyy";
        date.sendKeys(value.format(DateTimeFormatter.ofPattern(datePattern)));
        // Firefox сам переходит к часам; в Chromium стрелка выбирает следующий сегмент даты и времени.
        if (EnumSet.of(E2EBrowser.CHROME, E2EBrowser.EDGE).contains(browser)) {
            date.sendKeys(Keys.ARROW_RIGHT);
        }
        date.sendKeys(value.format(DateTimeFormatter.ofPattern("HHmm")));
        wait.until(ExpectedConditions.domPropertyToBe(date, "value", detectedAt));
    }

    /** Вводит количество пострадавших, включая некорректные значения для проверок валидации. */
    public void setVictimCount(String value) {
        replaceText(VICTIM_COUNT, value);
    }

    private void replaceText(By locator, String value) {
        WebElement field = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        field.clear();
        field.sendKeys(value);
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

    /** Нажимает кнопку отправки, не ожидая успешного сохранения некорректной формы. */
    public void submit() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("incident-save"))).click();
    }

    /** Читает состояние обязательного поля после попытки отправки. */
    public FieldValidation readValidation(String fieldId) {
        return readValidation(By.id(fieldId));
    }

    /** Читает состояние поля количества, ID которого генерируется компонентом формы. */
    public FieldValidation readVictimCountValidation() {
        return readValidation(VICTIM_COUNT);
    }

    private FieldValidation readValidation(By locator) {
        WebElement field = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        // Только чтение нативной валидации: значения и отправка изменяются действиями WebDriver.
        Map<?, ?> state = (Map<?, ?>) ((JavascriptExecutor) driver).executeScript("""
                const field = arguments[0];
                return {
                    label: field.labels[0].textContent.replace('*', '').trim(),
                    value: field.value,
                    valid: field.validity.valid,
                    valueMissing: field.validity.valueMissing,
                    focused: document.activeElement === field,
                    message: field.validationMessage
                };
                """, field);
        return new FieldValidation((String) state.get("label"), (String) state.get("value"),
                (Boolean) state.get("valid"), (Boolean) state.get("valueMissing"),
                (Boolean) state.get("focused"), (String) state.get("message"));
    }

    /** Снимок видимого поля и сообщения браузера без зависимости от языка браузера. */
    public record FieldValidation(String label, String value, boolean valid, boolean valueMissing,
                                  boolean focused, String message) { }

    /** Читает видимую ошибку прикладной валидации в открытой форме. */
    public String readSaveError() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector(".modal [role='alert']"))).getText();
    }

    /** Показывает, осталась ли форма открытой после отправки. */
    public boolean isOpen() {
        return driver.findElements(By.id("incident-form")).stream().anyMatch(WebElement::isDisplayed);
    }

    /** Сохраняет форму и ожидает её закрытия после успешного ответа API. */
    public IncidentsPage save() {
        submit();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("incident-form")));
        return new IncidentsPage(driver, baseUrl);
    }
}
