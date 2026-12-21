package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.function.Function;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса AnalyticsReportExecutor")
class AnalyticsReportExecutorTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    private static final OffsetDateTime FROM = START.atOffset(ZoneOffset.UTC);
    private static final OffsetDateTime TO = END.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @Mock private Function<AnalyticsQueryContext, String> query;
    @InjectMocks private AnalyticsReportExecutor executor;

    @Test
    @DisplayName("Исполнитель передаёт проверенный контекст в запрос и сохраняет исходный JSON")
    void executeReport() {
        // Подготовка временной службы и функции запроса.
        when(chronoService.toInstant(FROM)).thenReturn(START);
        when(chronoService.toInstant(TO)).thenReturn(END);
        when(chronoService.isBefore(START, END)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(FROM)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(TO)).thenReturn(true);
        when(chronoService.now()).thenReturn(END);
        when(chronoService.isDurationAtMost(START, END, 48, ChronoUnit.HOURS)).thenReturn(true);
        when(chronoService.truncate(START, ChronoUnit.HOURS)).thenReturn(START.truncatedTo(ChronoUnit.HOURS));
        when(query.apply(any())).thenReturn("{\"count\":3}");
        // Действие.
        var actual = Allure.step("Выполнить аналитический запрос", () -> executor.execute(FROM, TO, query));
        // Проверка переданного контекста и сохранённого результата.
        equal("Сравнить с ожидаемым значением: исходный json", "{\"count\":3}", actual.json());
        var expected = new AnalyticsQueryContext(new AnalyticsPeriod(START, END),
                new AnalyticsBuckets(AnalyticsBuckets.Unit.HOUR, 1, START.truncatedTo(ChronoUnit.HOURS), 0, 3600));
        equal("Сравнить с ожидаемым значением: контекст отчёта", expected, actual.context());
        verify(query).apply(expected);
        snapshot("Отчёт", actual);
    }

    @Test
    @DisplayName("Ошибочный период предотвращает выполнение SQL")
    void invalidPeriod() {
        // Подготовка: начало периода отсутствует.
        // Действие.
        var error = Allure.step("Отклонить запрос без начала периода", () -> assertThrows(BaseException.class,
                () -> executor.execute(null, TO, query)));
        // Проверка причины отказа и отсутствия SQL-запроса.
        equal("Сравнить причину отказа с ожидаемой бизнес-ошибкой", "Укажите начало периода раньше его окончания", error.getHumanMessage());
        verifyNoInteractions(query, chronoService);
    }
}
