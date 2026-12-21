package gov.mib.aims.backend.services.cleanup.status.precondition;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Очистка последствий")
@DisplayName("Тестирование класса IncidentExecutingPrecondition")
class IncidentExecutingPreconditionTest extends BaseFunctionalTest {
    @InjectMocks private IncidentExecutingPrecondition condition;

    @Test
    @DisplayName("Отсутствие обязательных данных отклоняется, заполненные данные допускаются")
    void checksRequiredState() {
        // Подготовка исходных данных.
        IncidentEntity entity = incident(IncidentStatus.DRAFT);
        var before = snapshot("Исходное состояние", entity);
        // Действие: проверка недопустимого состояния.
        BaseException error = Allure.step("Проверить предусловие без обязательных данных", () ->
                assertThrows(BaseException.class, () -> condition.check(entity)));
        // Проверка отказа и неизменности данных.
        equal("Сравнить причину отказа с ожидаемым результатом", "cleanup.not_allowed", error.getMessage());
        equal("Сравнить данные после отказа с ожидаемым результатом", before, snapshot("Фактические данные", entity));
        // Подготовка и действие для допустимого состояния.
        entity.setStatus(IncidentStatus.EXECUTING);
        var ready = snapshot("Допустимое состояние", entity);
        Allure.step("Проверить заполненные данные", () -> condition.check(entity));
        // Проверка отсутствия мутации.
        equal("Проверить сохранение допустимых данных", ready, snapshot("Данные после проверки", entity));
        // Подготовка завершённого инцидента и действие.
        entity.setStatus(IncidentStatus.EXECUTION_COMPLETED);
        var completed = snapshot("Завершённый инцидент", entity);
        Allure.step("Проверить завершённый инцидент", () -> condition.check(entity));
        // Проверка допустимости очистки после завершения исполнения.
        equal("Проверить неизменность завершённого инцидента", completed, snapshot("После проверки завершённого", entity));
    }
}
