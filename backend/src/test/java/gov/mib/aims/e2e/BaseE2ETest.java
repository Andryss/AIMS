package gov.mib.aims.e2e;

import gov.mib.aims.backend.BackendApplication;
import gov.mib.aims.backend.config.StorageProperties;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import gov.mib.aims.backend.support.AllureRunMetadataExtension;
import gov.mib.aims.backend.support.ParentSuite;
import io.qameta.allure.Allure;
import io.qameta.allure.jupiter.AllureJupiter;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.bidi.browsingcontext.BrowsingContext;
import org.openqa.selenium.bidi.browsingcontext.CaptureScreenshotParameters;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Реальный HTTP-стенд и новая браузерная сессия для каждого сценария. */
@SpringBootTest(classes = BackendApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureEmbeddedDatabase(
        refresh = AutoConfigureEmbeddedDatabase.RefreshMode.AFTER_EACH_TEST_METHOD,
        type = AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES,
        provider = AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY
)
@Import({E2EFixtures.class, BaseE2ETest.BrowserClockConfiguration.class})
@ExtendWith({AllureJupiter.class, AllureRunMetadataExtension.class})
@Tag("e2e")
@ParentSuite("Тестирование бизнес-цикла")
public abstract class BaseE2ETest {

    /** Сервер и настоящий браузер используют текущее время для периодов и сроков. */
    @TestConfiguration
    static class BrowserClockConfiguration {
        @Bean
        @Primary
        Clock e2eClock() {
            return Clock.systemUTC();
        }
    }

    private static final List<E2EBrowser> BROWSERS = List.of(E2EBrowser.values());
    private static final EnumSet<E2EBrowser> STARTED_BROWSERS = EnumSet.noneOf(E2EBrowser.class);

    @LocalServerPort
    private int port;
    @Autowired
    private StorageProperties storageProperties;
    @Autowired
    protected E2EFixtures fixtures;
    @TempDir
    private Path storage;
    protected WebDriver driver;
    protected ZoneId browserZone;

    @BeforeAll
    static void recordDatabaseVersionForAllure(@Autowired DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            System.setProperty("aims.test.environment.PostgreSQL",
                    connection.getMetaData().getDatabaseProductVersion());
        }
    }

    @BeforeEach
    void prepareTestEnvironment() {
        storageProperties.setBasePath(storage.toString());
    }

    protected static Stream<E2EBrowser> browsers() {
        return BROWSERS.stream();
    }

    protected void startBrowser(E2EBrowser browser) {
        Allure.step("Подготовить браузер " + browser, () -> configureBrowser(browser));
    }

    private void configureBrowser(E2EBrowser browser) {
        driver = browser.createDriver();
        driver.manage().window().setSize(new Dimension(1440, 1000));
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        String browserVersion = ((HasCapabilities) driver).getCapabilities().getBrowserVersion();
        String expectedVersion = System.getProperty("e2e." + browser.name().toLowerCase(Locale.ROOT) + ".version");
        if (!browserVersion.equals(expectedVersion)) {
            throw new IllegalStateException("Ожидался " + browser + " " + expectedVersion
                    + ", запущен " + browserVersion);
        }
        System.setProperty("aims.test.environment.Browser." + browser.name() + ".version", browserVersion);
        STARTED_BROWSERS.add(browser);
        System.setProperty("aims.test.environment.Browsers", STARTED_BROWSERS.stream()
                .map(E2EBrowser::toString).collect(Collectors.joining(", ")));
        String timezone = (String) ((JavascriptExecutor) driver)
                .executeScript("return Intl.DateTimeFormat().resolvedOptions().timeZone");
        browserZone = ZoneId.of(timezone);
        Allure.getLifecycle().updateTestMetadata(metadata -> metadata.getParameters().stream()
                .filter(parameter -> "Браузер".equals(parameter.getName()))
                .forEach(parameter -> parameter.setValue(browser + " (" + browserVersion + ")")));
    }

    @AfterEach
    void stopBrowser() {
        if (driver != null) {
            try {
                driver.quit();
            } finally {
                driver = null;
            }
        }
    }

    protected String baseUrl() {
        return "http://localhost:" + port + "/public";
    }

    /** Записывает UI-действие и снимок его результата в один шаг Allure. */
    protected void uiStep(String name, Runnable action) {
        uiStep(name, () -> {
            action.run();
            return null;
        });
    }

    /** Возвращает результат UI-действия после сохранения скриншота в Allure. */
    protected <T> T uiStep(String name, Supplier<T> action) {
        return Allure.step(name, () -> {
            T result = action.get();
            attachScreenshot(name);
            return result;
        });
    }

    private void attachScreenshot(String name) {
        BrowsingContext context = new BrowsingContext(driver, driver.getWindowHandle());
        CaptureScreenshotParameters parameters = new CaptureScreenshotParameters()
                .origin(CaptureScreenshotParameters.Origin.VIEWPORT)
                .imageFormat("image/webp", 0.75);
        AllureTestDataWriter.webp(name, Base64.getDecoder().decode(context.captureScreenshot(parameters)));
    }
}
