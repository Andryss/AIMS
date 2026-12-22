package gov.mib.aims.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Склад, регистрация экземпляра и его история. */
public class EquipmentWarehousePage extends EquipmentProcurementUi {
    private static final String LIST = "equipment-page";
    private static final String CARD = "equipment-detail-page";
    private static final String FORM = "//*[@role='dialog']";

    public EquipmentWarehousePage(WebDriver driver) {
        super(driver);
    }

    public void openWarehouse() {
        click(By.linkText("Склад"));
        ready(LIST);
    }

    public void search(String query, int expectedCount) {
        fill(By.cssSelector("#" + LIST + " input[aria-label='Поиск оборудования']"), query);
        wait.until(browser -> URLDecoder.decode(browser.getCurrentUrl(), StandardCharsets.UTF_8).contains("q=" + query));
        awaitCount(expectedCount);
    }

    public void filterAvailable(int expectedCount) {
        select(field("//*[@id='" + LIST + "']", "Состояние"), "AVAILABLE");
        wait.until(ExpectedConditions.urlContains("status=AVAILABLE"));
        awaitCount(expectedCount);
    }

    public void awaitCount(int count) {
        ready(LIST);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.cssSelector("#" + LIST + " .pagination__info"), "(" + count + " всего)"));
    }

    public void openCreate() {
        click(button("Добавить оборудование"));
        dialog("Добавить оборудование");
    }

    public void fillEquipment(String type, String model, String serial) {
        select(field(FORM, "Тип оборудования"), type);
        fill(field(FORM, "Модель / название"), model);
        fill(field(FORM, "Серийный номер"), serial);
    }

    public void saveNew(int expectedCount) {
        click(dialogButton("Сохранить"));
        dialogClosed();
        awaitCount(expectedCount);
    }

    public String equipmentRow(String serial) {
        return rowText(By.xpath("//*[@id='" + LIST + "']//td[normalize-space(.)='" + serial + "']"));
    }

    public void openEquipment(String serial) {
        click(By.xpath("//*[@id='" + LIST + "']//td[normalize-space(.)='" + serial + "']"));
        ready(CARD);
    }

    public String model() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#" + CARD + " h2"))).getText();
    }

    public String detail(String label) {
        return value(CARD, label);
    }

    public String history(String event) {
        By history = By.cssSelector("section[aria-label='История оборудования']");
        wait.until(ExpectedConditions.attributeToBe(history, "aria-busy", "false"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(history, event));
        wait.until(browser -> browser.findElement(history).findElements(By.cssSelector(".user-chip__login")).stream()
                .noneMatch(user -> user.getText().startsWith("#")));
        return driver.findElement(history).getText();
    }

    public boolean historyLinksMovement(long id) {
        return !driver.findElements(By.cssSelector("section[aria-label='История оборудования'] a[href$='/equipment-movements/" + id + "']")).isEmpty();
    }

    public void openAllMovements(long equipmentId) {
        click(By.linkText("Все движения оборудования"));
        wait.until(ExpectedConditions.urlContains("equipmentId=" + equipmentId));
        ready("equipment-movements-page");
    }
}
