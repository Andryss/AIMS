package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса ResponsibleAgentPrecondition")
class ResponsibleAgentPreconditionTest extends BaseFunctionalTest {
    @Mock private CurrentUserService currentUser;
    @InjectMocks private ResponsibleAgentPrecondition condition;

    @Test
    @DisplayName("Только назначенный ответственный может выполнить переход")
    void checksResponsibleUser() {
        // Подготовка данных без ответственного.
        var entity = incident(IncidentStatus.PREPARED_FOR_EXECUTION);
        // Действие.
        var absent = Allure.step("Проверить отсутствие ответственного", () -> assertThrows(BaseException.class,
                () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка отказа до чтения текущего пользователя.
        equal("Сравнить причину отсутствия ответственного с ожидаемым результатом", "validation.error", absent.getMessage());
        verifyNoInteractions(currentUser);
        // Подготовка чужого назначения и действие.
        entity.setResponsibleUserId(7L);
        when(currentUser.getCurrentUserId()).thenReturn(8L);
        var denied = Allure.step("Проверить переход чужим пользователем", () -> assertThrows(BaseException.class,
                () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка отказа в доступе.
        equal("Сравнить код отказа чужому пользователю с ожидаемым результатом", 403, denied.getCode());
        // Подготовка и действие назначенного пользователя.
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        var before = snapshot("Назначенный ответственный", entity);
        Allure.step("Выполнить проверку назначенного ответственного", () -> condition.check(new IncidentTransitionContext(entity, null)));
        // Проверка состояния.
        equal("Проверить неизменность назначения", before, snapshot("После проверки", entity));
    }
}
