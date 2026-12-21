package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.StoredFileEntity;
import gov.mib.aims.backend.generated.model.FileUploadResponse;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.when;

@Feature("Работа с файлами")
@DisplayName("Тестирование класса FileMapper")
class FileMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private FileMapper mapper;

    @Test
    @DisplayName("Ответ загрузки содержит метаданные файла и время в UTC")
    void response() {
        // Подготовка данных и часов.
        var entity = StoredFileEntity.builder().id(11L).storageId("internal").fileName("photo.png")
                .contentType("image/png").fileSize(1024L).createdAt(AT).build();
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        snapshot("Метаданные файла", entity);
        // Действие.
        var actual = Allure.step("Преобразовать метаданные файла", () -> mapper.toResponse(entity));
        // Проверка всех публичных полей.
        equal("Сравнить с ожидаемым значением: ответ загрузки", new FileUploadResponse().id(11L).fileName("photo.png")
                .contentType("image/png").fileSize(1024L).createdAt(UTC), actual);
    }
}
