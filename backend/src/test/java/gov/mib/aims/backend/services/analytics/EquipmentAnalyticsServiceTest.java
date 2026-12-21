package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.generated.model.AnalyticsMeta;
import gov.mib.aims.backend.generated.model.CountAnalyticsResponse;
import gov.mib.aims.backend.generated.model.EquipmentInventoryAnalyticsResponse;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.generated.model.ExpectedDeliveriesAnalyticsResponse;
import gov.mib.aims.backend.generated.model.OpenEquipmentRequestsAnalyticsResponse;
import gov.mib.aims.backend.generated.model.OutstandingEquipmentAnalyticsResponse;
import gov.mib.aims.backend.generated.model.TrendAnalyticsResponse;
import gov.mib.aims.backend.repository.analytics.EquipmentAnalyticsRepository;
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
@DisplayName("Тестирование класса EquipmentAnalyticsService")
class EquipmentAnalyticsServiceTest extends BaseFunctionalTest {
    private static final Instant START = Instant.parse("2026-11-24T09:15:00Z");
    private static final Instant BUCKET_ORIGIN = Instant.parse("2026-11-24T09:00:00Z");
    private static final Instant END = Instant.parse("2026-11-25T09:15:00Z");
    private static final OffsetDateTime FROM = START.atOffset(ZoneOffset.UTC);
    private static final OffsetDateTime TO = END.atOffset(ZoneOffset.UTC);
    @Mock private EquipmentAnalyticsRepository repository;
    @Mock private AnalyticsReportExecutor reports;
    @Mock private AnalyticsResponseMapper responseMapper;
    @InjectMocks private EquipmentAnalyticsService service;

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
        when(repository.receivedCount(START, END, null, null, null)).thenReturn(JSON);
        when(reports.execute(eq(FROM), eq(TO), any())).thenAnswer(invocation -> {
            Function<AnalyticsQueryContext, String> query = invocation.getArgument(2);
            equal("Сравнить исходный JSON с результатом запроса без фильтров", JSON, query.apply(CONTEXT));
            return REPORT;
        });
        when(responseMapper.toCount(REPORT)).thenReturn(expected);
        // Действие.
        var actual = Allure.step("Получить показатель без фильтров", () -> service.receivedCount(FROM, TO, null, null, null));
        // Проверка отсутствующих параметров и пустого результата.
        equal("Сравнить с ожидаемым значением: результат без фильтров", expected, actual);
        verify(repository).receivedCount(START, END, null, null, null);
    }

    @Test
    @DisplayName("Отказ исполнения запроса предотвращает преобразование ответа")
    void failedExecution() {
        // Подготовка отказа исполнителя при проверке периода.
        var failure = new IllegalArgumentException("Период недопустим");
        when(reports.execute(eq(FROM), eq(TO), any())).thenThrow(failure);
        // Действие.
        var actual = Allure.step("Передать ошибку исполнения запроса", () -> assertThrows(IllegalArgumentException.class,
                () -> service.receivedCount(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L)));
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
        when(repository.trend(start, END, origin, 3, 0, "NEURALYZER", 8L, 42L)).thenReturn(JSON);
        when(reports.execute(eq(from), eq(TO), any())).thenAnswer(invocation -> {
            Function<AnalyticsQueryContext, String> query = invocation.getArgument(2);
            equal("Сравнить JSON месячной динамики с результатом репозитория", JSON, query.apply(context));
            return report;
        });
        when(responseMapper.toTrend(report)).thenReturn(expected);
        snapshot("Период и отдельная граница месячных интервалов", context);
        // Действие.
        var actual = Allure.step("Получить динамику по трёхмесячным интервалам",
                () -> service.trend(from, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L));
        // Проверка результата и точных параметров SQL вместо секундного масштаба.
        equal("Сравнить месячный результат с ответом преобразователя", expected, actual);
        Allure.step("Проверить передачу origin, трёх месяцев, нуля секунд и выбранных фильтров", () ->
                verify(repository).trend(start, END, origin, 3, 0, "NEURALYZER", 8L, 42L));
        Allure.step("Проверить передачу полного месячного отчёта преобразователю", () ->
                verify(responseMapper).toTrend(report));
        verify(reports).execute(eq(from), eq(TO), any());
        verifyNoMoreInteractions(repository, reports, responseMapper);
    }

    private static Stream<Scenario> scenarios() {
        return Stream.of(
                new Scenario("Количество поступивших экземпляров за период",
                        service -> service.receivedCount(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.receivedCount(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество выданных экземпляров за период",
                        service -> service.issuedCount(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.issuedCount(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество возвращённых экземпляров за период",
                        service -> service.returnedCount(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.returnedCount(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Общее количество на границе периода",
                        service -> service.totalAtTo(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.totalAtTo(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество доступных экземпляров на границе периода",
                        service -> service.availableAtTo(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.availableAtTo(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Количество выданных экземпляров на границе периода",
                        service -> service.issuedAtTo(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.issuedAtTo(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toCount(REPORT), new CountAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Динамика событий с пустыми интервалами",
                        service -> service.trend(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.trend(START, END, BUCKET_ORIGIN, 0, 3600, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toTrend(REPORT), new TrendAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Остатки оборудования по типам",
                        service -> service.inventoryByType(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.inventoryByType(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toEquipmentInventory(REPORT), new EquipmentInventoryAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Открытые заявки по типам оборудования и операциям",
                        service -> service.openRequests(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.openRequests(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toOpenEquipmentRequests(REPORT), new OpenEquipmentRequestsAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Ожидаемые поставки по типам оборудования",
                        service -> service.expectedDeliveriesByType(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.expectedDeliveriesByType(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toExpectedDeliveries(REPORT), new ExpectedDeliveriesAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))),
                new Scenario("Активные выдачи по инцидентам и ответственным",
                        service -> service.outstandingByIncident(FROM, TO, EquipmentTypeApi.NEURALYZER, 8L, 42L),
                        repository -> repository.outstandingByIncident(START, END, "NEURALYZER", 8L, 42L),
                        mapper -> mapper.toOutstandingEquipment(REPORT), new OutstandingEquipmentAnalyticsResponse().meta(new AnalyticsMeta().recordsWithoutSnapshot(2L))));
    }

    private record Scenario(String name, Function<EquipmentAnalyticsService, Object> call,
            Function<EquipmentAnalyticsRepository, String> query, Function<AnalyticsResponseMapper, Object> map,
            Object expected) {
        @Override
        public String toString() {
            return name;
        }
    }
}
