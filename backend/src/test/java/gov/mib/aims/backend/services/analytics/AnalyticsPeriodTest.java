package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.exception.BaseException;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.exception;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса AnalyticsPeriod")
class AnalyticsPeriodTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    private static final OffsetDateTime FROM = START.atOffset(ZoneOffset.UTC);
    private static final OffsetDateTime TO = END.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;

    @Test
    @DisplayName("Корректный период сохраняет преобразованные UTC-границы")
    void validPeriod() {
        // Подготовка границ и результатов временной валидации.
        validChronology();
        when(chronoService.hasMicrosecondPrecision(FROM)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(TO)).thenReturn(true);
        when(chronoService.now()).thenReturn(END);
        // Действие.
        var actual = Allure.step("Проверить корректный период", () -> AnalyticsPeriod.of(FROM, TO, chronoService));
        // Проверка полуоткрытых границ.
        equal("Сравнить с ожидаемым значением: период", new AnalyticsPeriod(START, END), actual);
        snapshot("Проверенные UTC-границы", actual);
    }

    @Test
    @DisplayName("Отсутствующие границы отклоняются до обращения к часам")
    void missingBoundaries() {
        // Подготовка: обе границы отсутствуют.
        // Действие.
        var error = Allure.step("Отклонить отсутствующий период", () -> assertThrows(BaseException.class,
                () -> AnalyticsPeriod.of(null, null, chronoService)));
        // Проверка причины отказа.
        equal("Сравнить причину отказа с ожидаемой бизнес-ошибкой", "Укажите начало периода раньше его окончания", error.getHumanMessage());
        exception(error);
        verifyNoInteractions(chronoService);
    }

    @Test
    @DisplayName("Нестрогий порядок границ отклоняется")
    void reversedBoundaries() {
        // Подготовка преобразованных границ с отрицательным результатом сравнения.
        when(chronoService.toInstant(FROM)).thenReturn(START);
        when(chronoService.toInstant(TO)).thenReturn(END);
        // Действие.
        var error = Allure.step("Отклонить обратный порядок границ", () -> assertThrows(BaseException.class,
                () -> AnalyticsPeriod.of(TO, FROM, chronoService)));
        // Проверка ошибки и остановки дальнейшей валидации.
        equal("Сравнить причину отказа с ожидаемой бизнес-ошибкой", "Укажите начало периода раньше его окончания", error.getHumanMessage());
        verify(chronoService, never()).now();
    }

    @Test
    @DisplayName("Точность выше микросекунд отклоняется до проверки будущего")
    void excessivePrecision() {
        // Подготовка корректного порядка и недопустимой точности начала.
        var impreciseFrom = FROM.withNano(1);
        var impreciseStart = impreciseFrom.toInstant();
        when(chronoService.toInstant(impreciseFrom)).thenReturn(impreciseStart);
        when(chronoService.toInstant(TO)).thenReturn(END);
        when(chronoService.isBefore(impreciseStart, END)).thenReturn(true);
        // Действие.
        var error = Allure.step("Отклонить избыточную точность", () -> assertThrows(BaseException.class,
                () -> AnalyticsPeriod.of(impreciseFrom, TO, chronoService)));
        // Проверка причины отказа и отсутствия чтения текущего времени.
        equal("Сравнить причину отказа с ожидаемой бизнес-ошибкой", "Точность границ периода не должна превышать микросекунды", error.getHumanMessage());
        verify(chronoService, never()).now();
    }

    @Test
    @DisplayName("Период, заканчивающийся в будущем, отклоняется")
    void futureEnd() {
        // Подготовка периода, заканчивающегося позже текущего момента.
        validChronology();
        when(chronoService.hasMicrosecondPrecision(FROM)).thenReturn(true);
        when(chronoService.hasMicrosecondPrecision(TO)).thenReturn(true);
        when(chronoService.now()).thenReturn(START);
        when(chronoService.isAfter(END, START)).thenReturn(true);
        // Действие.
        var error = Allure.step("Отклонить будущее окончание периода", () -> assertThrows(BaseException.class,
                () -> AnalyticsPeriod.of(FROM, TO, chronoService)));
        // Проверка бизнес-ошибки.
        equal("Сравнить причину отказа с ожидаемой бизнес-ошибкой", "Окончание периода не может быть в будущем", error.getHumanMessage());
        exception(error);
    }

    private void validChronology() {
        when(chronoService.toInstant(FROM)).thenReturn(START);
        when(chronoService.toInstant(TO)).thenReturn(END);
        when(chronoService.isBefore(START, END)).thenReturn(true);
    }
}
