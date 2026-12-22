package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/** Поиск и создание записей базы знаний через видимый интерфейс. */
public class KnowledgeBasePage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    public record Species(String name, String description, int threatLevel) { }

    public KnowledgeBasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    public void open() {
        wait.until(ExpectedConditions.elementToBeClickable(By.linkText("База знаний"))).click();
        loaded();
    }

    public void loaded() {
        wait.until(ExpectedConditions.attributeToBe(By.id("alien-knowledge-base"), "aria-busy", "false"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("alien-knowledge-search")));
    }

    public AlienEditorForm create() {
        wait.until(ExpectedConditions.elementToBeClickable(By.id("alien-create"))).click();
        return new AlienEditorForm(driver);
    }

    /** Ждёт ответа по новому запросу, а не только наличия строки от предыдущего поиска. */
    public Species search(String query, String expectedName) {
        WebElement search = wait.until(ExpectedConditions.elementToBeClickable(By.id("alien-knowledge-search")));
        search.clear();
        search.sendKeys(query);
        wait.until(ExpectedConditions.urlContains("q=" + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8)));
        loaded();
        WebElement row = wait.until(browser -> browser.findElements(By.cssSelector("#alien-knowledge-base tbody tr"))
                .stream().filter(item -> item.findElement(By.cssSelector(".entity-link")).getText().equals(expectedName))
                .findFirst().orElse(null));
        List<WebElement> cells = row.findElements(By.tagName("td"));
        return new Species(cells.get(1).getText(), cells.get(2).getText(), Integer.parseInt(cells.get(3).getText()));
    }

    public KnowledgeSpeciesPage select(String name) {
        wait.until(ExpectedConditions.elementToBeClickable(By.linkText(name))).click();
        KnowledgeSpeciesPage card = new KnowledgeSpeciesPage(driver);
        card.read();
        return card;
    }

    public IncidentsPage openIncidents(String baseUrl) {
        wait.until(ExpectedConditions.elementToBeClickable(By.linkText("Инциденты"))).click();
        return new IncidentsPage(driver, baseUrl);
    }

    /** Читает полные сведения найденного вида в существующей панели привязки. */
    public Species pickerSpecies(String name) {
        WebElement card = wait.until(browser -> browser.findElements(By.cssSelector(".alien-picker-card")).stream()
                .filter(item -> item.findElement(By.cssSelector(".alien-card__name")).getText().equals(name))
                .findFirst().orElse(null));
        String description = card.findElement(By.cssSelector(".alien-card__description")).getText();
        String threat = card.findElement(By.cssSelector(".alien-card__meta")).getText();
        return new Species(name, description, Integer.parseInt(threat.replaceAll("\\D", "")));
    }
}
