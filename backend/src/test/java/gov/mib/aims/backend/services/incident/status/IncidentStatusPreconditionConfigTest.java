package gov.mib.aims.backend.services.incident.status;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.Set;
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
@DisplayName("Тестирование класса IncidentStatusPreconditionConfig")
class IncidentStatusPreconditionConfigTest extends BaseFunctionalTest {
    @Mock private CurrentUserService currentUser;
    @InjectMocks private IncidentStatusPreconditionConfig config;

    @Test
    @DisplayName("Ролевые предусловия разрешают доменную роль и администратора")
    void configuresDomainRoles() {
        // Подготовка фабрики с замоканным сервисом пользователя.
        var context = new IncidentTransitionContext(incident(IncidentStatus.DRAFT), null);
        when(currentUser.hasAnyRole(any(Role[].class))).thenReturn(true);
        // Действие.
        Allure.step("Проверить предусловия оператора, аналитика и агента", () -> {
            config.operatorRolePrecondition(currentUser).check(context);
            config.analystRolePrecondition(currentUser).check(context);
            config.agentRolePrecondition(currentUser).check(context);
        });
        // Проверка фактически переданных множеств ролей без зависимости от порядка Set.
        var captured = org.mockito.ArgumentCaptor.forClass(Role[].class);
        verify(currentUser, times(3)).hasAnyRole(captured.capture());
        equal("Сравнить роли оператора с ожидаемым результатом", Set.of(Role.OPERATOR, Role.ADMIN), Set.of(captured.getAllValues().get(0)));
        equal("Сравнить роли аналитика с ожидаемым результатом", Set.of(Role.ANALYST, Role.ADMIN), Set.of(captured.getAllValues().get(1)));
        equal("Сравнить роли агента с ожидаемым результатом", Set.of(Role.AGENT, Role.ADMIN), Set.of(captured.getAllValues().get(2)));
    }
}
