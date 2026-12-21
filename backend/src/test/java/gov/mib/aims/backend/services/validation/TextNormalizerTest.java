package gov.mib.aims.backend.services.validation;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Feature("Проверка входных данных")
@DisplayName("Тестирование класса TextNormalizer")
class TextNormalizerTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Текст обрезается по краям, отсутствие обязательного текста отклоняется")
    void normalizesText() {
        // Подготовка.
        String input = "  описание  ";
        // Вызов и проверки.
        Allure.step("Нормализовать обязательное и необязательное описание", () -> {
            equal("Сравнить обязательный текст с описанием без пробелов", "описание", TextNormalizer.required(input, "required"));
            equal("Сравнить необязательный текст с описанием без пробелов", "описание", TextNormalizer.optional(input));
            equal("Проверить сохранение отсутствующего значения", null, (Object) TextNormalizer.optional(null));
            equal("Сравнить код отказа для пустой строки с 400", 400,
                    assertThrows(BaseException.class, () -> TextNormalizer.required(" ", "required")).getCode());
            equal("Сравнить код отказа для null с 400", 400,
                    assertThrows(BaseException.class, () -> TextNormalizer.required(null, "required")).getCode());
        });
    }
}
