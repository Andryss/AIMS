package gov.mib.aims.backend.services;

import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.when;

@Feature("Работа со временем")
@DisplayName("Тестирование класса ChronoService")
class ChronoServiceTest extends BaseFunctionalTest {
    @Mock private Clock clock;
    @InjectMocks private ChronoService time;

    @Test
    @DisplayName("Часы обрезают наносекунды и представляют время в UTC")
    void normalizesUtcTime() {
        // Подготовка.
        Instant source = Instant.parse("2026-01-15T10:20:30.123456789Z");
        Instant expected = Instant.parse("2026-01-15T10:20:30.123456Z");
        when(clock.instant()).thenReturn(source);
        // Вызов.
        Instant now = Allure.step("Прочитать часы с точностью PostgreSQL", time::now);
        // Проверки.
        equal("Сравнить время с точностью до микросекунд", expected, now);
        equal("Сравнить локальное время с UTC", LocalDateTime.parse("2026-01-15T10:20:30.123456"), time.localDateTimeNow());
        equal("Сравнить время со смещением с UTC", expected.atOffset(ZoneOffset.UTC), time.offsetDateTimeNow());
        OffsetDateTime offset = OffsetDateTime.parse("2026-01-15T13:20:30.123456+03:00");
        equal("Сравнить момент входного времени с UTC", expected, time.toInstant(offset));
        equal("Сравнить локальное представление с нормализованным UTC", expected.atOffset(ZoneOffset.UTC).toLocalDateTime(),
                time.toLocalDateTime(offset));
        equal("Сравнить добавленное смещение с UTC", expected.atOffset(ZoneOffset.UTC),
                time.toOffsetDateTime(expected.atOffset(ZoneOffset.UTC).toLocalDateTime()));
        equal("Сравнить библиотечную дату с исходным моментом", Date.from(expected), time.toDate(expected));
        equal("Проверить микросекундную точность", true, time.hasMicrosecondPrecision(offset));
        equal("Проверить отклонение наносекундной точности", false,
                time.hasMicrosecondPrecision(source.atOffset(ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("Календарные границы и длительности вычисляются в UTC")
    void calculatesPeriods() {
        // Подготовка.
        Instant from = Instant.parse("2026-01-15T10:20:30Z");
        Instant to = Instant.parse("2026-03-01T10:20:30Z");
        // Вызов и проверки связанных календарных операций.
        Allure.step("Вычислить границы и длительности периода", () -> {
            equal("Сравнить начало месяца с 1 января", Instant.parse("2026-01-01T00:00:00Z"), time.startOfMonth(from));
            equal("Сравнить число календарных месяцев с 2", 2L, time.monthsBetween(from, to));
            equal("Сравнить прибавление часа с 11:20:30", Instant.parse("2026-01-15T11:20:30Z"),
                    time.plus(from, 1, ChronoUnit.HOURS));
            equal("Сравнить вычитание часа с 09:20:30", Instant.parse("2026-01-15T09:20:30Z"),
                    time.minus(from, 1, ChronoUnit.HOURS));
            equal("Сравнить округлённый момент с началом часа", Instant.parse("2026-01-15T10:00:00Z"),
                    time.truncate(from, ChronoUnit.HOURS));
            equal("Сравнить округлённую дату с началом суток", LocalDateTime.parse("2026-01-15T00:00:00"),
                    time.truncate(LocalDateTime.parse("2026-01-15T10:20:30"), ChronoUnit.DAYS));
            equal("Проверить строгий порядок начала и конца", true, time.isBefore(from, to));
            equal("Проверить обратный порядок", true, time.isAfter(to, from));
            equal("Проверить включительную границу длительности", true,
                    time.isDurationAtMost(from, from.plusSeconds(60), 60, ChronoUnit.SECONDS));
            equal("Проверить превышение длительности на секунду", false,
                    time.isDurationAtMost(from, from.plusSeconds(61), 60, ChronoUnit.SECONDS));
            equal("Сравнить длительность с 60 секундами", Duration.ofSeconds(60), time.seconds(60));
            equal("Сравнить строку UTC с ожидаемой датой", "2026-01-15",
                    time.formatUtc(LocalDateTime.parse("2026-01-15T10:20:30"), "yyyy-MM-dd"));
        });
    }
}
