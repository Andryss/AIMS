package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.generated.model.AnalyticsMeta;
import gov.mib.aims.backend.generated.model.CountAnalyticsResponse;
import gov.mib.aims.backend.generated.model.DurationAnalyticsResponse;
import gov.mib.aims.backend.generated.model.GroupedAnalyticsResponse;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.StaleIncidentAnalyticsResponse;
import gov.mib.aims.backend.generated.model.TrendAnalyticsResponse;
import gov.mib.aims.backend.repository.analytics.IncidentAnalyticsRepository;
import gov.mib.aims.backend.services.mapping.AnalyticsResponseMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.function.Function;
import java.util.stream.Stream;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса IncidentAnalyticsService")
class IncidentAnalyticsServiceTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant BUCKET_ORIGIN = Instant.parse("2026-11-24T09:00:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    private static final OffsetDateTime FROM = START.atOffset(ZoneOffset.UTC);
    private static final OffsetDateTime TO = END.atOffset(ZoneOffset.UTC);
    @Mock private IncidentAnalyticsRepository repository;
    @Mock private AnalyticsReportExecutor reports;
    @Mock private AnalyticsResponseMapper responseMapper;
    @InjectMocks private IncidentAnalyticsService service;

    private static final String JSON = "{\"result\":7}";
    private static final AnalyticsQueryContext CONTEXT = new AnalyticsQueryContext(new AnalyticsPeriod(START, END),
            new AnalyticsBuckets(AnalyticsBuckets.Unit.HOUR, 1, BUCKET_ORIGIN, 0, 3600));
    private static final AnalyticsReport REPORT = new AnalyticsReport(JSON, CONTEXT);

    @ParameterizedTest(name = "{0}")
    @MethodSource("scenarios")
    @DisplayName("Показатель передаёт границы, фильтры, масштаб и результат соответствующим зависимостям")
    void forwardsMetric(Scenario scenario) {
        // Подготовка репозитория, исполнителя запроса и преобразователя ответа.
        when(scenario.query().apply(repository)).thenReturn(JSON);
        when(reports.execute(eq(FROM), eq(TO), any())).thenAnswer(invocation -> {
            Function<AnalyticsQueryContext, String> query = invocation.getArgument(2);
            equal("Сравнить исходный JSON с результатом нужного запроса репозитория", JSON, query.apply(CONTEXT));
            return REPORT;
        });
        when(scenario.map().apply(responseMapper)).thenReturn(scenario.expected());
        snapshot("Параметры запроса", CONTEXT);
        // Действие.
        var actual = Allure.step("Получить показатель: " + scenario.name(), () -> scenario.call().apply(service));
        // Проверка результата и точных аргументов всех соседних компонентов.
        equal("Сравнить с ожидаемым значением: типизированный результат", scenario.expected(), actual);
        equal("Проверить возврат объекта, полученного от преобразователя", true, actual == scenario.expected());
        Allure.step("Проверить вызов нужного SQL с границами и фильтрами", () -> scenario.query().apply(verify(repository)));
        Allure.step("Проверить передачу полного отчёта преобразователю", () -> scenario.map().apply(verify(responseMapper)));
        verify(reports).execute(eq(FROM), eq(TO), any());
        verifyNoMoreInteractions(repository, reports, responseMapper);
    }

    @Test
    @DisplayName("Отсутствующие фильтры передаются в репозиторий как null")
    void withoutFilters() {
        // Подготовка ответа без ограничивающих фильтров.
        var expected = new CountAnalyticsResponse().count(0L);
        when(repository.createdCount(START, END, null, null, null)).thenReturn(JSON);
        when(reports.execute(eq(FROM), eq(TO), any())).thenAnswer(invocation -> {
            Function<AnalyticsQueryContext, String> query = invocation.getArgument(2);
            equal("Сравнить исходный JSON с результатом запроса без фильтров", JSON, query.apply(CONTEXT));
            return REPORT;
        });
        when(responseMapper.toCount(REPORT)).thenReturn(expected);
        // Действие.
        var actual = Allure.step("Получить показатель без фильтров", () -> service.createdCount(FROM, TO, null, null, null));
        // Проверка отсутствующих параметров и пустого результата.
        equal("Сравнить с ожидаемым значением: результат без фильтров", expected, actual);
        verify(repository).createdCount(START, END, null, null, null);
    }

    @Test
    @DisplayName("Отказ исполнения запроса предотвращает преобразование ответа")
    void failedExecution() {
        // Подготовка отказа исполнителя при проверке периода.
        var failure = new IllegalArgumentException("Период недопустим");
        when(reports.execute(eq(FROM), eq(TO), any())).thenThrow(failure);
        // Действие.
        var actual = Allure.step("Передать ошибку исполнения запроса", () -> assertThrows(IllegalArgumentException.class,
                () -> service.createdCount(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L)));
        // Проверка исходной ошибки и отсутствия побочных вызовов.
        equal("Проверить передачу исходной ошибки без подмены", failure, actual);
        verifyNoInteractions(repository, responseMapper);
    }

    @Test
    @DisplayName("Месячная динамика передаёт отдельное начало интервалов, шаг три месяца и нулевые секунды")
    void monthlyTrend() {
        // Подготовка диапазона из 241 месяца и согласованного месячного масштаба.
        var start = Instant.parse("2006-11-24T09:15:00Z");
        var origin = Instant.parse("2006-11-01T00:00:00Z");
        var from = start.atOffset(ZoneOffset.UTC);
        var context = new AnalyticsQueryContext(new AnalyticsPeriod(start, END),
                new AnalyticsBuckets(AnalyticsBuckets.Unit.MONTH, 3, origin, 3, 0));
        var report = new AnalyticsReport(JSON, context);
        var expected = new TrendAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(4L));
        when(repository.trend(start, END, origin, 3, 0, "CONTACT_SUSPECT", 6L, 8L)).thenReturn(JSON);
        when(reports.execute(eq(from), eq(TO), any())).thenAnswer(invocation -> {
            Function<AnalyticsQueryContext, String> query = invocation.getArgument(2);
            equal("Сравнить JSON месячной динамики с результатом репозитория", JSON, query.apply(context));
            return report;
        });
        when(responseMapper.toTrend(report)).thenReturn(expected);
        snapshot("Период и отдельная граница месячных интервалов", context);
        // Действие.
        var actual = Allure.step("Получить динамику по трёхмесячным интервалам",
                () -> service.trend(from, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L));
        // Проверка результата и точных параметров SQL вместо секундного масштаба.
        equal("Сравнить месячный результат с ответом преобразователя", expected, actual);
        Allure.step("Проверить передачу origin, трёх месяцев, нуля секунд и выбранных фильтров", () ->
                verify(repository).trend(start, END, origin, 3, 0, "CONTACT_SUSPECT", 6L, 8L));
        Allure.step("Проверить передачу полного месячного отчёта преобразователю", () ->
                verify(responseMapper).toTrend(report));
        verify(reports).execute(eq(from), eq(TO), any());
        verifyNoMoreInteractions(repository, reports, responseMapper);
    }

    private static Stream<Scenario> scenarios() {
        return Stream.of(
                new Scenario("Количество созданных инцидентов за период",
                        service -> service.createdCount(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.createdCount(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество завершённых инцидентов за период",
                        service -> service.completedCount(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.completedCount(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Общее количество на границе периода",
                        service -> service.totalAtTo(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.totalAtTo(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество завершённых инцидентов на границе периода",
                        service -> service.completedAtTo(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.completedAtTo(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество открытых инцидентов на границе периода",
                        service -> service.openAtTo(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.openAtTo(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Перцентили длительности завершённых инцидентов",
                        service -> service.completionDuration(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.completionDuration(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toDuration(REPORT), new DurationAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Динамика событий с пустыми интервалами",
                        service -> service.trend(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.trend(START, END, BUCKET_ORIGIN, 0, 3600, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toTrend(REPORT), new TrendAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Распределение исторического среза по статусам",
                        service -> service.byStatus(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byStatus(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Распределение инцидентов по типам событий",
                        service -> service.byEventType(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byEventType(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Распределение инцидентов по принятому уровню угрозы",
                        service -> service.byThreatLevel(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byThreatLevel(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Распределение инцидентов по количеству пострадавших",
                        service -> service.byVictimCount(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byVictimCount(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Распределение исторического среза по видам",
                        service -> service.byAlien(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byAlien(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Наиболее частые локации с группой остальных",
                        service -> service.byLocation(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.byLocation(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toGrouped(REPORT), new GroupedAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Десять давно не изменявшихся инцидентов и их полное количество",
                        service -> service.stale(FROM, TO, IncidentEventTypeApi.CONTACT_SUSPECT, 6L, 8L),
                        repository -> repository.stale(START, END, "CONTACT_SUSPECT", 6L, 8L),
                        mapper -> mapper.toStaleIncident(REPORT), new StaleIncidentAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))));
    }

    private record Scenario(String name, Function<IncidentAnalyticsService, Object> call,
            Function<IncidentAnalyticsRepository, String> query, Function<AnalyticsResponseMapper, Object> map,
            Object expected) {
        @Override
        public String toString() {
            return name;
        }
    }
}
