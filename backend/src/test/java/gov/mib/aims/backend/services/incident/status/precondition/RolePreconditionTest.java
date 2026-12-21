package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса RolePrecondition")
class RolePreconditionTest extends BaseFunctionalTest {
    @Mock private CurrentUserService currentUser;

    @Test
    @DisplayName("Разрешённая роль допускает переход, отсутствие роли отклоняется")
    void validatesAllowedRole() {
        // Подготовка предусловия с замоканным сервисом пользователя.
        var condition = new RolePrecondition(currentUser, Role.OPERATOR);
        var context = new IncidentTransitionContext(incident(IncidentStatus.DRAFT), null);
        // Действие.
        var error = Allure.step("Проверить пользователя без роли оператора", () -> assertThrows(BaseException.class,
                () -> condition.check(context)));
        // Проверка причины отказа.
        equal("Сравнить код отказа с ожидаемым результатом", 403, error.getCode());
        // Подготовка роли и действие.
        when(currentUser.hasAnyRole(Role.OPERATOR)).thenReturn(true);
        var before = snapshot("Контекст", context);
        Allure.step("Проверить оператора", () -> condition.check(context));
        // Проверка неизменности контекста и переданной роли.
        equal("Сравнить контекст после проверки с ожидаемым результатом", before, snapshot("Фактический контекст", context));
        verify(currentUser, times(2)).hasAnyRole(Role.OPERATOR);
    }
}
