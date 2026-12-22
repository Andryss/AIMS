package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;

import java.util.List;

/** Заявки из инцидента, складская обработка и выбор экземпляра и получателя. */
public class EquipmentMovementPage extends EquipmentProcurementUi {
    private static final String CARD = "equipment-movement-detail-page";
    private static final String LIST = "equipment-movements-page";
    private static final String FORM = "//*[@role='dialog']";
    private static final By STATUS = By.cssSelector("select[aria-label='Статус заявки']");

    public EquipmentMovementPage(WebDriver driver) {
        super(driver);
    }

    public void openIncidentEquipment() {
        click(By.id("incident-tab-equipment"));
        wait.until(ExpectedConditions.elementToBeClickable(button("Заявка на выдачу")));
    }

    public void openCreateIssue() {
        click(button("Заявка на выдачу"));
        dialog("Заявка на выдачу");
    }

    public void fillIssue(String type, int quantity, String comment) {
        select(field(FORM, "Тип оборудования"), type);
        fill(field(FORM, "Количество"), Integer.toString(quantity));
        fill(field(FORM, "Комментарий"), comment);
    }

    public long submitIssue() {
        click(dialogButton("Создать заявку"));
        dialogClosed();
        By first = By.cssSelector("#incident-tab-panel-equipment tbody tr:first-child td:first-child a");
        String text = wait.until(ExpectedConditions.visibilityOfElementLocated(first)).getText();
        return Long.parseLong(text.substring(text.indexOf('#') + 1));
    }

    public void openMovements() {
        click(By.linkText("Движение оборудования"));
        ready(LIST);
    }

    public void filterIncident(long incidentId) {
        fill(field("//*[@id='" + LIST + "']", "Инцидент"), Long.toString(incidentId));
        wait.until(ExpectedConditions.urlContains("incidentId=" + incidentId));
        ready(LIST);
    }

    public String movementRow(long movementId) {
        return rowText(By.linkText("Заявка #" + movementId));
    }

    public void openMovement(long id) {
        click(By.linkText("Заявка #" + id));
        ready(CARD);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("#" + CARD + " h2"), "Заявка #" + id));
    }

    public String detail(String label) {
        return value(CARD, label);
    }

    public String status() {
        List<org.openqa.selenium.WebElement> selects = driver.findElements(STATUS);
        return selects.isEmpty() ? detail("Статус") : new Select(selects.get(0)).getFirstSelectedOption().getText();
    }

    public List<String> statusOptions() {
        return options(STATUS);
    }

    public void process() {
        select(STATUS, "PROCESSING");
        wait.until(browser -> "Обрабатывается".equals(status()));
        wait.until(ExpectedConditions.elementToBeClickable(STATUS));
    }

    public void openIssueCompletion() {
        select(STATUS, "COMPLETED");
        dialog("Выдача оборудования");
    }

    public void selectEquipment(String serial) {
        fill(By.cssSelector("[role='dialog'] input[aria-label='Поиск оборудования']"), serial);
        click(By.cssSelector("[role='dialog'] button[aria-label='Добавить " + serial + "']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.cssSelector("[role='dialog'] section[aria-label='Выбранное оборудование']"), serial));
    }

    public String selection() {
        return driver.findElement(By.cssSelector("[role='dialog'] section[aria-label='Выбранное оборудование']")).getText();
    }

    public void searchRecipient(String prefix) {
        fill(field(FORM, "Получатель"), prefix);
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[role='dialog'] ul[aria-label='Найденные сотрудники']")));
    }

    public void selectRecipient(String login) {
        click(By.cssSelector("[role='dialog'] button[aria-label='" + login + "']"));
        wait.until(ExpectedConditions.attributeToBe(field(FORM, "Получатель"), "value", login));
    }

    public void completeIssue() {
        click(dialogButton("Выдать"));
        dialogClosed();
        wait.until(browser -> "Выполнена".equals(status()));
    }

    public boolean returnAvailable() {
        return wait.until(ExpectedConditions.elementToBeClickable(button("Оформить возврат"))).isDisplayed();
    }

    public String issuedEquipmentRow(String serial) {
        return rowText(By.xpath("//*[@id='" + CARD + "']//td[normalize-space(.)='" + serial + "']"));
    }
}
