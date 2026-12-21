package gov.mib.aims.backend.metrics;

import gov.mib.aims.backend.annotation.ExcludeFromCoverageGenerated;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read-only PostgreSQL size and record gauges exported to Prometheus.
 */
@ExcludeFromCoverageGenerated("Инфраструктурные метрики исключены из области тестирования")
@Component
@RequiredArgsConstructor
public class DatabaseMetrics implements MeterBinder {

    private static final List<String> TABLES = List.of("incident", "entity_history", "stored_file");

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("aims.volume.database.bytes", () -> query(
                        "select pg_database_size(current_database())"))
                .description("Allocated PostgreSQL database size, excluding WAL")
                .baseUnit("bytes").register(registry);
        for (String table : TABLES) {
            String qualifiedName = "public." + table;
            Gauge.builder("aims.volume.table.bytes", () -> query(
                            "select pg_total_relation_size(?::regclass)", qualifiedName))
                    .tag("table", table).baseUnit("bytes").register(registry);
            Gauge.builder("aims.volume.records", () -> query("select count(*) from " + qualifiedName))
                    .tag("table", table).register(registry);
        }
        Gauge.builder("aims.volume.uploaded.bytes", () -> query(
                        "select coalesce(sum(file_size), 0) from public.stored_file"))
                .description("Logical uploaded file size recorded in PostgreSQL")
                .baseUnit("bytes").register(registry);
    }

    private long query(String sql, Object... parameters) {
        return jdbcTemplate.queryForObject(sql, Long.class, parameters);
    }
}
