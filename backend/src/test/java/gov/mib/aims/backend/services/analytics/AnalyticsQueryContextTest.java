package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса AnalyticsQueryContext")
class AnalyticsQueryContextTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    private static final OffsetDateTime FROM = START.atOffset(ZoneOffset.UTC);
    private static final OffsetDateTime TO = END.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;

    @Test
    @DisplayName("Контекст объединяет проверенный период и выбранный масштаб")
    void context() {
        // Подготовка управляемых ответов временной службы.
        when(chronoService.toInstant(FROM)).thenReturn(START);
        when(chronoService.toInstant(TO)).thenReturn(END);
        when(chronoService.isBefore(START, END)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(FROM)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(TO)).thenReturn(true);
        when(chronoService.now()).thenReturn(END);
        when(chronoService.isDurationAtMost(START, END, 48, ChronoUnit.HOURS)).thenReturn(true);
        when(chronoService.truncate(START, ChronoUnit.HOURS)).thenReturn(START.truncatedTo(ChronoUnit.HOURS));
        // Действие.
        var actual = Allure.step("Создать контекст аналитического запроса", () -> AnalyticsQueryContext.of(FROM, TO, chronoService));
        // Проверка границ и согласованности масштаба.
        equal("Сравнить с ожидаемым значением: нижняя граница", START, actual.from());
        equal("Сравнить с ожидаемым значением: верхняя граница", END, actual.to());
        equal("Сравнить с ожидаемым значением: период", new AnalyticsPeriod(START, END), actual.period());
        equal("Сравнить с ожидаемым значением: масштаб", new AnalyticsBuckets(AnalyticsBuckets.Unit.HOUR, 1, START.truncatedTo(ChronoUnit.HOURS), 0, 3600), actual.buckets());
        verify(chronoService).isDurationAtMost(START, END, 48, ChronoUnit.HOURS);
        snapshot("Контекст запроса", actual);
    }
}
