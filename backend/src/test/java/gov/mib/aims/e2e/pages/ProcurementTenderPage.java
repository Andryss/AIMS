package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;

import java.util.List;

/** Создание и редактирование тендера, предложения и выбор победителя. */
public class ProcurementTenderPage extends EquipmentProcurementUi {
    private static final String CARD = "tender-detail-page";
    private static final String FORM = "//*[@role='dialog']";
    private static final By STATUS = By.cssSelector("select[aria-label='Статус тендера']");

    public ProcurementTenderPage(WebDriver driver) {
        super(driver);
    }

    public void openTenders() {
        click(By.linkText("Тендеры"));
        ready("tenders-page");
    }

    public void openCreate() {
        click(button("Создать тендер"));
        dialog("Создать тендер");
    }

    public void fillTender(String type, int quantity, String conditions) {
        select(field(FORM, "Тип оборудования"), type);
        fill(field(FORM, "Количество оборудования"), Integer.toString(quantity));
        fill(field(FORM, "Условия закупки"), conditions);
    }

    public long saveTender() {
        click(dialogButton("Сохранить"));
        dialogClosed();
        ready(CARD);
        String heading = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#" + CARD + " h2"))).getText();
        return Long.parseLong(heading.substring(heading.indexOf('#') + 1));
    }

    public void openTender(long id) {
        click(By.linkText("Тендер #" + id));
        ready(CARD);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("#" + CARD + " h2"), "Тендер #" + id));
        participantsReady();
    }

    public void backToList() {
        click(By.xpath("//*[@id='" + CARD + "']//a[contains(.,'К списку')]"));
        ready("tenders-page");
    }

    public String tenderRow(long id) {
        return rowText(By.linkText("Тендер #" + id));
    }

    public String detail(String label) {
        return value(CARD, label);
    }

    public String status() {
        List<WebElement> selects = driver.findElements(STATUS);
        return selects.isEmpty() ? detail("Статус") : new Select(selects.get(0)).getFirstSelectedOption().getText();
    }

    public List<String> statusOptions() {
        return options(STATUS);
    }

    public void openEdit() {
        participantsReady();
        click(By.cssSelector("button[aria-label='Редактировать тендер']"));
        dialog("Редактировать тендер");
    }

    public String formValue(String label) {
        return driver.findElement(field(FORM, label)).getDomProperty("value");
    }

    private void participantsReady() {
        wait.until(ExpectedConditions.attributeToBe(By.id("participants"), "aria-busy", "false"));
    }

    public String participants() {
        participantsReady();
        return driver.findElement(By.id("participants")).getText();
    }

    public void openAddParticipant() {
        click(button("Добавить участника"));
        dialog("Добавить участника");
    }

    public void fillParticipant(String organization, String proposal) {
        fill(field(FORM, "Организация"), organization);
        fill(field(FORM, "Предложение"), proposal);
    }

    public void saveParticipant(String organization) {
        click(dialogButton("Сохранить"));
        dialogClosed();
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("participants"), organization));
        participantsReady();
    }

    private By participant(String organization) {
        return By.xpath("//*[@id='participants']//tr[td[normalize-space(.)='" + organization + "']]");
    }

    public String participantRow(String organization) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(participant(organization))).getText();
    }

    public boolean winnerSelectionAvailable(String organization) {
        return driver.findElement(participant(organization)).findElement(By.xpath(".//button[normalize-space(.)='Выбрать победителя']")).isEnabled();
    }

    public void chooseWinner(String organization) {
        WebElement row = wait.until(ExpectedConditions.visibilityOfElementLocated(participant(organization)));
        row.findElement(By.xpath(".//button[normalize-space(.)='Выбрать победителя']")).click();
        dialog("Выбрать победителя");
    }

    public String winnerConfirmation() {
        return driver.findElement(By.cssSelector("[role='dialog']")).getText();
    }

    public void confirmWinner() {
        click(dialogButton("Подтвердить"));
        dialogClosed();
        wait.until(browser -> "Ожидание поставки".equals(status()));
        participantsReady();
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("participants"), "Победитель"));
    }

    public void followWinner() {
        click(By.cssSelector("#" + CARD + " a[href='#participants']"));
        wait.until(ExpectedConditions.urlContains("#participants"));
        participantsReady();
    }
}
