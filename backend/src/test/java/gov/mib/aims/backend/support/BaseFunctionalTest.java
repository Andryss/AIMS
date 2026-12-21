package gov.mib.aims.backend.support;

import io.qameta.allure.jupiter.AllureJupiter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Общая настройка Mockito, Allure и метаданных функционального прогона.
 */
@ExtendWith({AllureJupiter.class, MockitoExtension.class, AllureRunMetadataExtension.class})
@ParentSuite("Функциональное тестирование")
@Tag("functional")
public abstract class BaseFunctionalTest {
}
