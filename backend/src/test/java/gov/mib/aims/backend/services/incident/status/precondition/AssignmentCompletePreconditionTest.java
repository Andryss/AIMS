package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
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
@DisplayName("Тестирование класса AssignmentCompletePrecondition")
class AssignmentCompletePreconditionTest extends BaseFunctionalTest {
    @InjectMocks private AssignmentCompletePrecondition condition;

    @Test
    @DisplayName("Отсутствие обязательных данных отклоняется, заполненные данные допускаются")
    void checksRequiredState() {
        // Подготовка исходных данных.
        IncidentEntity entity = incident(IncidentStatus.PREPARATION_FOR_EXECUTION);
        var before = snapshot("Исходное состояние", entity);
        // Действие: проверка недопустимого состояния.
        BaseException error = Allure.step("Проверить предусловие без обязательных данных", () ->
                assertThrows(BaseException.class, () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка отказа и неизменности данных.
        equal("Сравнить причину отказа с ожидаемым результатом", "validation.error", error.getMessage());
        equal("Сравнить данные после отказа с ожидаемым результатом", before, snapshot("Фактические данные", entity));
        // Подготовка назначенного ответственного без исполнителей и действие.
        entity.setResponsibleUserId(7L);
        entity.setExecutorUserIds(null);
        var nullExecutors = Allure.step("Проверить отсутствующий список исполнителей", () -> assertThrows(BaseException.class,
                () -> condition.check(new IncidentTransitionContext(entity, null))));
        entity.setExecutorUserIds(List.of());
        var emptyExecutors = Allure.step("Проверить пустой список исполнителей", () -> assertThrows(BaseException.class,
                () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка причины отказов.
        equal("Сравнить причину отказа при отсутствующем списке исполнителей с ожидаемым результатом", "At least one executor must be assigned", nullExecutors.getHumanMessage());
        equal("Сравнить причину отказа при пустом списке исполнителей с ожидаемым результатом", "At least one executor must be assigned", emptyExecutors.getHumanMessage());
        // Подготовка и действие для допустимого состояния.
        entity.setExecutorUserIds(List.of(8L));
        var ready = snapshot("Допустимое состояние", entity);
        Allure.step("Проверить заполненные данные", () -> condition.check(new IncidentTransitionContext(entity, null)));
        // Проверка отсутствия мутации.
        equal("Проверить сохранение допустимых данных", ready, snapshot("Данные после проверки", entity));
    }
}
