package gov.mib.aims.backend.services.analytics;

import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Аналитика")
@DisplayName("Тестирование класса IncidentAnalyticsFilter")
class IncidentAnalyticsFilterTest extends BaseFunctionalTest {


    @Test
    @DisplayName("Заданный фильтр передаёт имя перечисления в SQL, отсутствие фильтра сохраняет null")
    void optionalEnumName() {
        // Подготовка фильтров с заданным и отсутствующим значением.
        var selected = new IncidentAnalyticsFilter(IncidentEventTypeApi.CONTACT_SUSPECT, null, null);
        var absent = new IncidentAnalyticsFilter(null, null, null);
        // Действие.
        var actualSelected = Allure.step("Получить имя выбранного фильтра", selected::eventTypeName);
        var actualAbsent = Allure.step("Получить отсутствующее имя фильтра", absent::eventTypeName);
        // Проверка параметров SQL.
        equal("Сравнить с ожидаемым значением: выбранное значение", "CONTACT_SUSPECT", actualSelected);
        equal("Проверить отсутствие имени фильтра в SQL", null, actualAbsent);
        snapshot("Исходный фильтр", selected);
    }
}
