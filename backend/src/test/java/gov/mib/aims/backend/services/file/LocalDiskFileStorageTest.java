package gov.mib.aims.backend.services.file;

import gov.mib.aims.backend.config.StorageProperties;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@Feature("Работа с файлами")
@DisplayName("Тестирование класса LocalDiskFileStorage")
class LocalDiskFileStorageTest extends BaseFunctionalTest {
    @Mock private StorageProperties properties;
    @Mock private ChronoService time;
    @InjectMocks private LocalDiskFileStorage storage;
    @TempDir private Path directory;

    @Test
    @DisplayName("Записанный файл читается без изменения байтов и удаляется")
    void storesReadsDeletes() {
        // Подготовка.
        when(properties.getBasePath()).thenReturn(directory.toString());
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        when(time.now()).thenReturn(now);
        byte[] content = {1, 2, 3};
        // Вызов.
        var file = Allure.step("Записать файл из трёх байтов", () ->
                storage.store("image.png", "image/png", new ByteArrayInputStream(content), 3));
        // Проверки.
        equal("Сравнить прочитанные байты с исходными", content, storage.read(file.storageId()).orElseThrow());
        equal("Сравнить имя файла с image.png", "image.png", file.originalFileName());
        equal("Сравнить время записи с фиксированным", now, file.storedAt());
        equal("Сравнить размер файла с 3", 3L, file.sizeBytes());
        Allure.step("Удалить сохранённый файл", () -> storage.delete(file.storageId()));
        equal("Проверить отсутствие файла после удаления", true, storage.read(file.storageId()).isEmpty());
    }

    @Test
    @DisplayName("Ошибка чтения потока не оставляет частичный файл")
    void cleansPartialWrite() throws Exception {
        // Подготовка.
        when(properties.getBasePath()).thenReturn(directory.toString());
        InputStream broken = new InputStream() {
            private int reads;
            @Override
            public int read() throws IOException {
                if (reads++ == 0) {
                    return 1;
                }
                throw new IOException("interrupted upload");
            }
        };
        // Вызов.
        Allure.step("Попытаться записать прерванный поток", () -> assertThrows(IllegalStateException.class,
                () -> storage.store("broken", "image/png", broken, 2)));
        // Проверки.
        try (var files = Files.list(directory)) {
            equal("Сравнить число оставшихся файлов с 0", 0L, files.count());
        }
    }
}
