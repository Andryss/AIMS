package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.generated.model.AnalyticsBucketUnitApi;
import gov.mib.aims.backend.generated.model.AnalyticsMeta;
import gov.mib.aims.backend.generated.model.CountAnalyticsResponse;
import gov.mib.aims.backend.generated.model.DurationAnalyticsResponse;
import gov.mib.aims.backend.generated.model.EquipmentInventoryAnalyticsResponse;
import gov.mib.aims.backend.generated.model.ExpectedDeliveriesAnalyticsResponse;
import gov.mib.aims.backend.generated.model.GroupedAnalyticsResponse;
import gov.mib.aims.backend.generated.model.OpenEquipmentRequestsAnalyticsResponse;
import gov.mib.aims.backend.generated.model.OutstandingEquipmentAnalyticsResponse;
import gov.mib.aims.backend.generated.model.StaleIncidentAnalyticsResponse;
import gov.mib.aims.backend.generated.model.TrendAnalyticsResponse;
import gov.mib.aims.backend.generated.model.UpcomingReleasesAnalyticsResponse;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.analytics.AnalyticsBuckets;
import gov.mib.aims.backend.services.analytics.AnalyticsPeriod;
import gov.mib.aims.backend.services.analytics.AnalyticsQueryContext;
import gov.mib.aims.backend.services.analytics.AnalyticsReport;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Аналитика")
@DisplayName("Тестирование класса AnalyticsResponseMapper")
class AnalyticsResponseMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @Mock private ObjectMapperWrapper objectMapper;
    @InjectMocks private AnalyticsResponseMapper mapper;

    @Test
    @DisplayName("Ответ CountAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapCount() {
        // Подготовка типизированного результата десериализации.
        var response = new CountAnalyticsResponse();
        response.count(42L);
        // Действие и проверка обогащения метаданных.
        check(response, CountAnalyticsResponse.class, mapper::toCount, CountAnalyticsResponse::getMeta,
                CountAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.HOUR);
        equal("Сравнить с ожидаемым значением: количество из sql сохранено", 42L, response.getCount());
    }

    @Test
    @DisplayName("Ответ GroupedAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapGrouped() {
        // Подготовка типизированного результата десериализации.
        var response = new GroupedAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, GroupedAnalyticsResponse.class, mapper::toGrouped, GroupedAnalyticsResponse::getMeta,
                GroupedAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.DAY);

    }

    @Test
    @DisplayName("Ответ TrendAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapTrend() {
        // Подготовка типизированного результата десериализации.
        var response = new TrendAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, TrendAnalyticsResponse.class, mapper::toTrend, TrendAnalyticsResponse::getMeta,
                TrendAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.MONTH);

    }

    @Test
    @DisplayName("Ответ DurationAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapDuration() {
        // Подготовка типизированного результата десериализации.
        var response = new DurationAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, DurationAnalyticsResponse.class, mapper::toDuration, DurationAnalyticsResponse::getMeta,
                DurationAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.HOUR);

    }

    @Test
    @DisplayName("Ответ StaleIncidentAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapStaleIncident() {
        // Подготовка типизированного результата десериализации.
        var response = new StaleIncidentAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, StaleIncidentAnalyticsResponse.class, mapper::toStaleIncident, StaleIncidentAnalyticsResponse::getMeta,
                StaleIncidentAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.DAY);

    }

    @Test
    @DisplayName("Ответ EquipmentInventoryAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapEquipmentInventory() {
        // Подготовка типизированного результата десериализации.
        var response = new EquipmentInventoryAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, EquipmentInventoryAnalyticsResponse.class, mapper::toEquipmentInventory, EquipmentInventoryAnalyticsResponse::getMeta,
                EquipmentInventoryAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.MONTH);

    }

    @Test
    @DisplayName("Ответ OpenEquipmentRequestsAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapOpenEquipmentRequests() {
        // Подготовка типизированного результата десериализации.
        var response = new OpenEquipmentRequestsAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, OpenEquipmentRequestsAnalyticsResponse.class, mapper::toOpenEquipmentRequests, OpenEquipmentRequestsAnalyticsResponse::getMeta,
                OpenEquipmentRequestsAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.HOUR);

    }

    @Test
    @DisplayName("Ответ ExpectedDeliveriesAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapExpectedDeliveries() {
        // Подготовка типизированного результата десериализации.
        var response = new ExpectedDeliveriesAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, ExpectedDeliveriesAnalyticsResponse.class, mapper::toExpectedDeliveries, ExpectedDeliveriesAnalyticsResponse::getMeta,
                ExpectedDeliveriesAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.DAY);

    }

    @Test
    @DisplayName("Ответ OutstandingEquipmentAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapOutstandingEquipment() {
        // Подготовка типизированного результата десериализации.
        var response = new OutstandingEquipmentAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, OutstandingEquipmentAnalyticsResponse.class, mapper::toOutstandingEquipment, OutstandingEquipmentAnalyticsResponse::getMeta,
                OutstandingEquipmentAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.MONTH);

    }

    @Test
    @DisplayName("Ответ UpcomingReleasesAnalyticsResponse получает метаданные периода и сохраняет полноту истории")
    void mapUpcomingReleases() {
        // Подготовка типизированного результата десериализации.
        var response = new UpcomingReleasesAnalyticsResponse();

        // Действие и проверка обогащения метаданных.
        check(response, UpcomingReleasesAnalyticsResponse.class, mapper::toUpcomingReleases, UpcomingReleasesAnalyticsResponse::getMeta,
                UpcomingReleasesAnalyticsResponse::setMeta, AnalyticsBuckets.Unit.HOUR);

    }

    @Test
    @DisplayName("Ошибка чтения результата аналитики передаётся вызывающему коду")
    void malformedReport() {
        // Подготовка ошибки десериализации.
        var report = new AnalyticsReport("bad", null);
        var failure = new IllegalStateException("Некорректный JSON");
        when(objectMapper.readValue("bad", CountAnalyticsResponse.class)).thenThrow(failure);
        // Действие.
        var actual = Allure.step("Прочитать некорректный результат аналитики", () -> assertThrows(
                IllegalStateException.class, () -> mapper.toCount(report)));
        // Проверка исходной ошибки и отсутствия обращения к часам.
        equal("Проверить передачу исходного исключения без подмены", failure, actual);
        verifyNoInteractions(chronoService);
    }

    private <T> void check(T response, Class<T> type,
            Function<AnalyticsReport, T> operation,
            Function<T, AnalyticsMeta> getMeta, BiConsumer<T, AnalyticsMeta> setMeta,
            AnalyticsBuckets.Unit unit) {
        // Подготовка отчёта, часов и исходной полноты истории.
        var end = AT.plus(1, ChronoUnit.DAYS);
        var context = new AnalyticsQueryContext(
                new AnalyticsPeriod(AT, end),
                new AnalyticsBuckets(unit, 2, AT, 0, 3600));
        var report = new AnalyticsReport("sql-result", context);
        setMeta.accept(response, new AnalyticsMeta().recordsWithoutSnapshot(5L));
        when(objectMapper.readValue(report.json(), type)).thenReturn(response);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(end)).thenReturn(end.atOffset(ZoneOffset.UTC));
        when(chronoService.offsetDateTimeNow()).thenReturn(UTC.plusDays(2));
        // Действие.
        var actual = Allure.step("Обогатить метаданные " + type.getSimpleName(), () -> operation.apply(report));
        // Проверка всех метаданных и сохранения десериализованных данных.
        equal("Сравнить границы, время формирования, масштаб и полноту истории с ожидаемыми", new AnalyticsMeta().from(UTC).to(end.atOffset(ZoneOffset.UTC)).generatedAt(UTC.plusDays(2))
                .bucketUnit(AnalyticsBucketUnitApi.valueOf(unit.name())).bucketStep(2).recordsWithoutSnapshot(5L),
                getMeta.apply(actual));
        equal("Проверить использование объекта, прочитанного из результата SQL", true, actual == response);
        snapshot("Результат аналитики с метаданными", actual);
        verify(objectMapper).readValue(report.json(), type);
    }
}
