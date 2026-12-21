package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentTransitionContext")
class IncidentTransitionContextTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Комментарий очищается, ограничивается по длине и не переносится между контекстами")
    void normalizesExcerpt() {
        // Подготовка независимых контекстов.
        var entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        var longText = "а".repeat(121);
        snapshot("Длинный комментарий", longText);
        // Действие.
        var excerpt = Allure.step("Сократить длинный комментарий", () -> new IncidentTransitionContext(entity, "  " + longText + "  ").commentExcerpt());
        // Проверка значений на границе длины и отсутствующих комментариев.
        equal("Сравнить сокращение до 120 символов с многоточием с ожидаемым результатом", "а".repeat(120) + "…", excerpt);
        equal("Проверить сохранение комментария длиной ровно 120 символов", "а".repeat(120), new IncidentTransitionContext(entity, "а".repeat(120)).commentExcerpt());
        equal("Проверить удаление пробелов", "Уточнить", new IncidentTransitionContext(entity, "  Уточнить  ").commentExcerpt());
        equal("Сравнить отсутствующий комментарий с ожидаемым результатом", null, new IncidentTransitionContext(entity, null).commentExcerpt());
        equal("Сравнить пустой комментарий с ожидаемым результатом", null, new IncidentTransitionContext(entity, "   ").commentExcerpt());
    }
}
