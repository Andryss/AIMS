package gov.mib.aims.backend.services.query;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Feature("Поиск и пагинация")
@DisplayName("Тестирование класса PageParameters")
class PageParametersTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Пагинация применяет значения по умолчанию и ограничения размера")
    void createsPageRequests() {
        // Подготовка и вызов.
        var standard = Allure.step("Создать страницу с параметрами по умолчанию", () -> PageParameters.of(null, null));
        var explicit = Allure.step("Создать вторую страницу из 100 элементов", () -> PageParameters.of(2, 100).toPageable());
        // Проверки.
        equal("Сравнить номер стандартной страницы с 0", 0, standard.page());
        equal("Сравнить стандартный размер с 20", 20, standard.size());
        equal("Сравнить размер endpoint по умолчанию с 10", 10, PageParameters.of(null, null, 10).size());
        equal("Сравнить смещение страницы с 200", 200L, explicit.getOffset());
        Allure.step("Проверить отказ для размера 101", () ->
                equal("Сравнить код отказа с 400", 400,
                        assertThrows(BaseException.class, () -> PageParameters.of(0, 101)).getCode()));
    }
}
