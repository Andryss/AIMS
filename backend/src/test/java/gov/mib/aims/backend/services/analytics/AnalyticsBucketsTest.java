package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса AnalyticsBuckets")
class AnalyticsBucketsTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    @Mock private ChronoService chronoService;

    @Test
    @DisplayName("Короткий период использует часовые интервалы с началом по UTC")
    void hourly() {
        // Подготовка короткого периода и ответов часов.
        var period = new AnalyticsPeriod(START, END);
        var boundary = START.truncatedTo(ChronoUnit.HOURS);
        when(chronoService.isDurationAtMost(START, END, 48, ChronoUnit.HOURS)).thenReturn(true);
        when(chronoService.truncate(START, ChronoUnit.HOURS)).thenReturn(boundary);
        // Действие.
        var actual = Allure.step("Выбрать часовой масштаб", () -> AnalyticsBuckets.forPeriod(period, chronoService));
        // Проверка единицы, шага, границы и SQL-интервала.
        equal("Сравнить с ожидаемым значением: часовые интервалы", new AnalyticsBuckets(AnalyticsBuckets.Unit.HOUR, 1, boundary, 0, 3600), actual);
        verify(chronoService, never()).startOfMonth(any());
    }

    @Test
    @DisplayName("Средний период использует дневные интервалы")
    void daily() {
        // Подготовка периода, превышающего часовой масштаб.
        var end = START.plus(49, ChronoUnit.HOURS);
        var period = new AnalyticsPeriod(START, end);
        var boundary = START.truncatedTo(ChronoUnit.DAYS);
        when(chronoService.isDurationAtMost(START, end, 48, ChronoUnit.HOURS)).thenReturn(false);
        when(chronoService.isDurationAtMost(START, end, 90, ChronoUnit.DAYS)).thenReturn(true);
        when(chronoService.truncate(START, ChronoUnit.DAYS)).thenReturn(boundary);
        // Действие.
        var actual = Allure.step("Выбрать дневной масштаб", () -> AnalyticsBuckets.forPeriod(period, chronoService));
        // Проверка дневного SQL-интервала.
        equal("Сравнить с ожидаемым значением: дневные интервалы", new AnalyticsBuckets(AnalyticsBuckets.Unit.DAY, 1, boundary, 0, 86400), actual);
    }

    @Test
    @DisplayName("Длинный период укрупняет месяцы и исключает верхнюю границу")
    void monthlyWithPointLimit() {
        // Подготовка диапазона из 241 календарного месяца.
        var start = Instant.parse("2006-11-24T09:15:00Z");
        var period = new AnalyticsPeriod(start, END);
        var first = Instant.parse("2006-11-01T00:00:00Z");
        var lastIncluded = END.minusNanos(1);
        when(chronoService.startOfMonth(start)).thenReturn(first);
        when(chronoService.minus(END, 1, ChronoUnit.NANOS)).thenReturn(lastIncluded);
        when(chronoService.monthsBetween(first, lastIncluded)).thenReturn(240L);
        // Действие.
        var actual = Allure.step("Выбрать месячный масштаб с ограничением точек", () -> AnalyticsBuckets.forPeriod(period, chronoService));
        // Проверка округления шага вверх и полуоткрытого интервала.
        equal("Сравнить с ожидаемым значением: месячные интервалы", new AnalyticsBuckets(AnalyticsBuckets.Unit.MONTH, 3, first, 3, 0), actual);
        verify(chronoService).monthsBetween(first, lastIncluded);
    }
}
