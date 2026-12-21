package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Аналитика")
@DisplayName("Тестирование класса EquipmentAnalyticsFilter")
class EquipmentAnalyticsFilterTest extends BaseFunctionalTest {


    @Test
    @DisplayName("Заданный фильтр передаёт имя перечисления в SQL, отсутствие фильтра сохраняет null")
    void optionalEnumName() {
        // Подготовка фильтров с заданным и отсутствующим значением.
        var selected = new EquipmentAnalyticsFilter(EquipmentTypeApi.NEURALYZER, null, null);
        var absent = new EquipmentAnalyticsFilter(null, null, null);
        // Действие.
        var actualSelected = Allure.step("Получить имя выбранного фильтра", selected::equipmentTypeName);
        var actualAbsent = Allure.step("Получить отсутствующее имя фильтра", absent::equipmentTypeName);
        // Проверка параметров SQL.
        equal("Сравнить с ожидаемым значением: выбранное значение", "NEURALYZER", actualSelected);
        equal("Проверить отсутствие имени фильтра в SQL", null, actualAbsent);
        snapshot("Исходный фильтр", selected);
    }
}
