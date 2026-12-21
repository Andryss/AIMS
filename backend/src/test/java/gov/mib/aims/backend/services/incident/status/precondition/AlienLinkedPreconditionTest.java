package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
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

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса AlienLinkedPrecondition")
class AlienLinkedPreconditionTest extends BaseFunctionalTest {
    @InjectMocks private AlienLinkedPrecondition condition;

    @Test
    @DisplayName("Отсутствие обязательных данных отклоняется, заполненные данные допускаются")
    void checksRequiredState() {
        // Подготовка исходных данных.
        IncidentEntity entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        var before = snapshot("Исходное состояние", entity);
        // Действие: проверка недопустимого состояния.
        BaseException error = Allure.step("Проверить предусловие без обязательных данных", () ->
                assertThrows(BaseException.class, () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка отказа и неизменности данных.
        equal("Сравнить причину отказа с ожидаемым результатом", "incident.invalid_status_transition", error.getMessage());
        equal("Сравнить данные после отказа с ожидаемым результатом", before, snapshot("Фактические данные", entity));
        // Подготовка и действие для допустимого состояния.
        entity.setAlienId(100L);
        var ready = snapshot("Допустимое состояние", entity);
        Allure.step("Проверить заполненные данные", () -> condition.check(new IncidentTransitionContext(entity, null)));
        // Проверка отсутствия мутации.
        equal("Проверить сохранение допустимых данных", ready, snapshot("Данные после проверки", entity));
    }
}
