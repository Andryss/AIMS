package gov.mib.aims.e2e;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;

import java.util.Map;

/** Поддерживаемые браузеры и их настройки для E2E-сценариев. */
public enum E2EBrowser {
    CHROME("Chrome") {
        @Override
        public WebDriver createDriver() {
            ChromeOptions options = new ChromeOptions();
            options.setCapability("webSocketUrl", true);
            options.addArguments("--headless", "--lang=ru-RU");
            if ("true".equalsIgnoreCase(System.getenv("CI"))) {
                options.addArguments("--no-sandbox");
            }
            options.setBrowserVersion(System.getProperty("e2e.chrome.version"));
            // Проверка готовых тестовых паролей блокирует действия после входа.
            options.setExperimentalOption("prefs", Map.of("profile.password_manager_leak_detection", false));
            return new ChromeDriver(options);
        }
    },
    FIREFOX("Firefox") {
        @Override
        public WebDriver createDriver() {
            FirefoxOptions options = new FirefoxOptions();
            options.setCapability("webSocketUrl", true);
            options.addArguments("-headless");
            options.setBrowserVersion(System.getProperty("e2e.firefox.version"));
            return new FirefoxDriver(options);
        }
    },
    EDGE("Edge") {
        @Override
        public WebDriver createDriver() {
            EdgeOptions options = new EdgeOptions();
            options.setCapability("webSocketUrl", true);
            options.addArguments("--headless", "--lang=ru-RU");
            if ("true".equalsIgnoreCase(System.getenv("CI"))) {
                options.addArguments("--no-sandbox");
            }
            options.setBrowserVersion(System.getProperty("e2e.edge.version"));
            return new EdgeDriver(options);
        }
    };

    private final String displayName;

    E2EBrowser(String displayName) {
        this.displayName = displayName;
    }

    /** Создаёт отдельную браузерную сессию для одного запуска сценария. */
    public abstract WebDriver createDriver();

    /** Определяет браузер по типу созданного драйвера. */
    public static E2EBrowser fromDriver(WebDriver driver) {
        if (driver instanceof ChromeDriver) {
            return CHROME;
        }
        if (driver instanceof FirefoxDriver) {
            return FIREFOX;
        }
        if (driver instanceof EdgeDriver) {
            return EDGE;
        }
        throw new IllegalArgumentException("Неподдерживаемый тип драйвера: " + driver.getClass().getName());
    }

    @Override
    public String toString() {
        return displayName;
    }
}
