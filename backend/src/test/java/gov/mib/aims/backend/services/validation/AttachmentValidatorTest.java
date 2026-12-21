package gov.mib.aims.backend.services.validation;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.repository.StoredFileRepository;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.util.List;
import java.util.Set;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Работа с файлами")
@DisplayName("Тестирование класса AttachmentValidator")
class AttachmentValidatorTest extends BaseFunctionalTest {
    @Mock private StoredFileRepository files;
    @InjectMocks private AttachmentValidator validator;

    @Test
    @DisplayName("Объединение вложений сохраняет порядок и удаляет повторы")
    void mergesAttachments() {
        // Подготовка.
        when(files.countByIdIn(Set.of(2L, 3L))).thenReturn(2L);
        // Вызов.
        var result = Allure.step("Добавить файлы 2 и 3 к вложениям 1 и 2", () ->
                validator.merge(List.of(1L, 2L), List.of(2L, 3L), 3));
        // Проверки.
        equal("Сравнить вложения с упорядоченным списком 1, 2, 3", List.of(1L, 2L, 3L), result);
    }

    @Test
    @DisplayName("Список фотографий проверяется одним запросом, пустые вложения допустимы")
    void validatesExistingFiles() {
        // Подготовка.
        when(files.countByIdIn(Set.of(1L, 2L))).thenReturn(2L);
        // Вызов.
        Allure.step("Проверить два уникальных файла в пределах лимита", () ->
                validator.assertDistinctWithinLimit(List.of(1L, 2L), 2, "limit"));
        validator.assertAllExist(null);
        validator.assertAllExist(List.of());
        // Проверки.
        Allure.step("Проверить единственный запрос существования файлов", () ->
                verify(files, times(1)).countByIdIn(Set.of(1L, 2L)));
        equal("Сравнить пустое объединение с пустым списком", List.of(), validator.merge(null, null, 2));
    }

    @Test
    @DisplayName("Несуществующее вложение останавливает объединение файлов")
    void rejectsMissingAttachment() {
        // Подготовка: из двух новых файлов существует только один.
        when(files.countByIdIn(Set.of(1L, 2L))).thenReturn(1L);
        var existing = new java.util.ArrayList<>(List.of(9L));
        // Вызов.
        var error = Allure.step("Добавить файлы 1 и 2 при отсутствии одного из них", () ->
                assertThrows(BaseException.class, () -> validator.merge(existing, List.of(1L, 2L), 3)));
        // Проверки причины отказа и исходного состояния.
        equal("Сравнить причину отказа с incident.attachment_not_found", "incident.attachment_not_found", error.getMessage());
        equal("Сравнить код отсутствующего файла с 404", 404, error.getCode());
        equal("Сравнить исходные вложения после отказа со списком 9", List.of(9L), existing);
    }

    @Test
    @DisplayName("Повторы и превышение лимита отклоняются до сохранения")
    void rejectsInvalidLists() {
        // Подготовка и вызов.
        Allure.step("Попытаться передать повторяющиеся фотографии", () ->
                equal("Сравнить код отказа с 400", 400, assertThrows(BaseException.class,
                        () -> validator.assertDistinctWithinLimit(List.of(1L, 1L), 2, "limit")).getCode()));
        // Проверки.
        Allure.step("Проверить отсутствие обращений к файлам для неверного списка", () -> verifyNoInteractions(files));
        when(files.countByIdIn(Set.of(2L))).thenReturn(1L);
        Allure.step("Попытаться превысить лимит объединённых вложений", () ->
                equal("Сравнить код отказа с 400", 400, assertThrows(BaseException.class,
                        () -> validator.merge(List.of(1L), List.of(2L), 1)).getCode()));
    }
}
