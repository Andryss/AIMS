package gov.mib.aims.backend.services.file;

import gov.mib.aims.backend.entity.StoredFileEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.BatchFilesRequest;
import gov.mib.aims.backend.generated.model.FileUploadResponse;
import gov.mib.aims.backend.model.FileDescriptor;
import gov.mib.aims.backend.repository.StoredFileRepository;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.mapping.FileMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с файлами")
@DisplayName("Тестирование класса FileService")
class FileServiceTest extends BaseFunctionalTest {
    @Mock private FileStorage storage;
    @Mock private StoredFileRepository files;
    @Mock private CurrentUserService currentUser;
    @Mock private FileMapper mapper;
    @Mock private MultipartFile upload;
    @InjectMocks private FileService service;

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @ParameterizedTest(name = "{displayName}: статус транзакции {0}, удаление {1}")
    @CsvSource({"0,false", "1,true"})
    @DisplayName("Файл удаляется при откате и сохраняется при подтверждении транзакции")
    void handlesTransactionOutcome(int status, boolean delete) throws Exception {
        // Подготовка данных и поведения зависимостей.
        TransactionSynchronizationManager.initSynchronization();
        when(upload.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[]{1, 2}));
        when(upload.getSize()).thenReturn(2L);
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        var descriptor = new FileDescriptor("stored-id", "file", "application/octet-stream", 2L,
                Instant.parse("2026-01-01T00:00:00Z"));
        when(storage.store(eq("file"), eq("application/octet-stream"), any(), eq(2L))).thenReturn(descriptor);
        when(files.save(any())).thenAnswer(call -> call.getArgument(0));
        when(mapper.toResponse(any())).thenReturn(new FileUploadResponse().id(9L));
        // Вызов.
        var response = Allure.step("Загрузить файл без имени и MIME-типа", () -> service.upload(upload));
        // Проверки.
        var captured = ArgumentCaptor.forClass(StoredFileEntity.class);
        verify(files).save(captured.capture());
        equal("Сравнить ID ответа с 9", 9L, response.getId());
        equal("Сравнить автора метаданных с пользователем 7", 7L, captured.getValue().getCreatedByUserId());
        equal("Сравнить ключ хранилища с stored-id", "stored-id", captured.getValue().getStorageId());
        equal("Сравнить размер метаданных с 2", 2L, captured.getValue().getFileSize());
        equal("Сравнить имя по умолчанию с file", "file", captured.getValue().getFileName());
        Allure.step("Завершить транзакцию со статусом " + status, () ->
                TransactionSynchronizationManager.getSynchronizations().get(0).afterCompletion(status));
        Allure.step("Проверить удаление согласно исходу транзакции", () ->
                verify(storage, times(delete ? 1 : 0)).delete("stored-id"));
    }

    @Test
    @DisplayName("Скачивание возвращает байты и метаданные, отсутствующий файл даёт отказ")
    void downloadsStoredFile() {
        // Подготовка.
        var entity = new StoredFileEntity();
        entity.setStorageId("key");
        entity.setFileName("photo.png");
        entity.setContentType("image/png");
        when(files.findById(9L)).thenReturn(Optional.of(entity));
        when(storage.read("key")).thenReturn(Optional.of(new byte[]{3, 4}));
        // Вызов.
        var result = Allure.step("Скачать файл 9", () -> service.download(9L));
        // Проверки.
        equal("Сравнить скачанные байты с 3 и 4", new byte[]{3, 4}, result.content());
        equal("Сравнить имя с photo.png", "photo.png", result.fileName());
        equal("Сравнить MIME-тип с image/png", "image/png", result.contentType());
        Allure.step("Проверить отказ для отсутствующего файла 99", () ->
                equal("Сравнить код отказа с 404", 404,
                        assertThrows(BaseException.class, () -> service.download(99L)).getCode()));
    }

    @Test
    @DisplayName("Метаданные возвращаются в порядке запроса с пропуском отсутствующих файлов")
    void batchesMetadata() {
        // Подготовка.
        var file = new StoredFileEntity();
        file.setId(9L);
        var ids = List.of(9L, 10L, 9L);
        when(files.findAllById(ids)).thenReturn(List.of(file));
        when(mapper.toResponse(file)).thenReturn(new FileUploadResponse().id(9L));
        // Вызов.
        var result = Allure.step("Запросить метаданные 9, 10, 9", () -> service.batch(new BatchFilesRequest().ids(ids)));
        // Проверки.
        equal("Сравнить порядок ID с 9, 9", List.of(9L, 9L),
                result.getItems().stream().map(FileUploadResponse::getId).toList());
        Allure.step("Проверить отсутствие чтения содержимого", () -> verifyNoInteractions(storage));
    }

    @Test
    @DisplayName("Ошибка чтения загружаемого потока возвращает отказ без записи файла")
    void rejectsUnreadableUpload() throws Exception {
        // Подготовка ошибки входного потока.
        when(upload.getInputStream()).thenThrow(new java.io.IOException("interrupted upload"));
        // Вызов.
        var error = Allure.step("Попытаться загрузить недоступный поток файла", () ->
                assertThrows(BaseException.class, () -> service.upload(upload)));
        // Проверки причины отказа и отсутствия побочных действий.
        equal("Сравнить код ошибки загрузки с 500", 500, error.getCode());
        equal("Сравнить причину ошибки с file.upload_failed", "file.upload_failed", error.getMessage());
        Allure.step("Проверить отсутствие записи файла и его метаданных", () ->
                verifyNoInteractions(storage, files, currentUser, mapper));
    }

    @Test
    @DisplayName("Пустая загрузка и неположительные идентификаторы отклоняются")
    void rejectsInvalidInput() {
        // Подготовка и вызов.
        Allure.step("Попытаться загрузить отсутствующий файл", () ->
                equal("Сравнить код отказа с 400", 400, assertThrows(BaseException.class,
                        () -> service.upload(null)).getCode()));
        Allure.step("Попытаться запросить файл с ID 0", () ->
                equal("Сравнить код отказа с 400", 400, assertThrows(BaseException.class,
                        () -> service.batch(new BatchFilesRequest().ids(List.of(0L)))).getCode()));
        // Проверки.
        Allure.step("Проверить отсутствие обращения к БД и хранилищу", () -> verifyNoInteractions(files, storage));
    }
}
