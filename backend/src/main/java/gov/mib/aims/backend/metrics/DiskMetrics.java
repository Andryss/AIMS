package gov.mib.aims.backend.metrics;

import gov.mib.aims.backend.annotation.ExcludeFromCoverageGenerated;
import gov.mib.aims.backend.config.StorageProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Attachment file sizes and filesystem capacity gauges exported to Prometheus.
 */
@ExcludeFromCoverageGenerated("Инфраструктурные метрики исключены из области тестирования")
@Component
@RequiredArgsConstructor
public class DiskMetrics implements MeterBinder {

    private final StorageProperties storageProperties;

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("aims.volume.storage.bytes", this, DiskMetrics::storageBytes)
                .description("Logical size of files present in the attachment directory")
                .baseUnit("bytes").register(registry);
        Gauge.builder("aims.volume.storage.disk.bytes", () -> diskBytes(FileStore::getTotalSpace))
                .tag("state", "total").baseUnit("bytes").register(registry);
        Gauge.builder("aims.volume.storage.disk.bytes", () -> diskBytes(
                        store -> store.getTotalSpace() - store.getUnallocatedSpace()))
                .tag("state", "used").baseUnit("bytes").register(registry);
        Gauge.builder("aims.volume.storage.disk.bytes", () -> diskBytes(FileStore::getUsableSpace))
                .tag("state", "available").baseUnit("bytes").register(registry);
    }

    private long storageBytes() {
        Path root = Path.of(storageProperties.getBasePath());
        if (Files.notExists(root)) {
            return 0;
        }
        try (var paths = Files.walk(root.toRealPath())) {
            return paths.filter(Files::isRegularFile).mapToLong(path -> {
                try {
                    return Files.size(path);
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
            }).sum();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private long diskBytes(DiskSpaceReader reader) {
        Path root = Path.of(storageProperties.getBasePath()).toAbsolutePath();
        while (Files.notExists(root) && root.getParent() != null) {
            root = root.getParent();
        }
        try {
            return reader.read(Files.getFileStore(root.toRealPath()));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @FunctionalInterface
    private interface DiskSpaceReader {
        long read(FileStore store) throws IOException;
    }
}
