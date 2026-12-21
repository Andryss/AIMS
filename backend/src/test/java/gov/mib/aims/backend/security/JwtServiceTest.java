package gov.mib.aims.backend.security;

import gov.mib.aims.backend.config.JwtProperties;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.*;
import org.mockito.Mock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.when;

@Feature("Аутентификация и профиль пользователя")
@DisplayName("Тестирование класса JwtService")
class JwtServiceTest extends BaseFunctionalTest {
    @Mock private JwtProperties properties;
    @Mock private ChronoService time;

    @Test
    @DisplayName("Выпущенный JWT содержит логин и перестаёт действовать после срока")
    void issuesAndExpiresToken() {
        // Подготовка.
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Instant expires = now.plusSeconds(60);
        when(properties.getSecret()).thenReturn("test-signing-key-with-at-least-thirty-two-characters");
        when(properties.getExpirationMs()).thenReturn(60000L);
        when(time.now()).thenReturn(now);
        when(time.plus(now, 60000L, ChronoUnit.MILLIS)).thenReturn(expires);
        when(time.toDate(now)).thenReturn(Date.from(now));
        when(time.toDate(expires)).thenReturn(Date.from(expires));
        var service = new JwtService(properties, time);
        // Вызов.
        String token = Allure.step("Выпустить токен для analyst", () -> service.generateToken("analyst"));
        // Проверки.
        equal("Сравнить логин из токена с analyst", "analyst", service.extractLogin(token));
        equal("Проверить действительность до истечения срока", true, service.isTokenValid(token));
        when(time.now()).thenReturn(expires.plusSeconds(1));
        when(time.toDate(expires.plusSeconds(1))).thenReturn(Date.from(expires.plusSeconds(1)));
        equal("Проверить отказ после срока действия", false, service.isTokenValid(token));
        equal("Проверить отказ для строки без JWT", false, service.isTokenValid("not-a-token"));
    }
}
