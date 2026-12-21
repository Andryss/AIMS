package gov.mib.aims.backend.services.auth;

import gov.mib.aims.backend.entity.RoleEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.Permission;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.RoleRepository;
import gov.mib.aims.backend.security.UserInfo;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Аутентификация и профиль пользователя")
@DisplayName("Тестирование класса CurrentUserService")
class CurrentUserServiceTest extends BaseFunctionalTest {
    @Mock private RoleRepository roles;
    @Mock private Authentication authentication;
    @InjectMocks private CurrentUserService service;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Текущий пользователь определяется по principal, ролям и разрешениям")
    void readsIdentityAndPermissions() {
        // Подготовка.
        UserInfo info = new UserInfo(7L, "analyst");
        Role role = Role.values()[0];
        Permission permission = Permission.values()[0];
        RoleEntity entity = new RoleEntity();
        entity.setName(role.getCode());
        when(authentication.getPrincipal()).thenReturn(info);
        doReturn(List.of(new SimpleGrantedAuthority(permission.getCode()))).when(authentication).getAuthorities();
        when(roles.findAllByUserId(7L)).thenReturn(List.of(entity));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        // Вызов и проверки публичных представлений одной идентичности.
        Allure.step("Прочитать текущего пользователя и проверить доступ", () -> {
            equal("Сравнить идентичность с пользователем 7", info, service.getCurrentUserInfo());
            equal("Сравнить ID с 7", 7L, service.getCurrentUserId());
            equal("Сравнить логин с analyst", "analyst", service.getCurrentLogin());
            equal("Проверить разрешение из Authentication", true, service.hasPermission(permission));
            equal("Проверить роль из репозитория", true, service.hasAnyRole(role));
            equal("Проверить отсутствие посторонней роли", false, service.hasAnyRole("UNKNOWN"));
        });
    }

    @Test
    @DisplayName("Отсутствующая или чужая идентичность не позволяет получить пользователя")
    void rejectsMissingIdentity() {
        // Подготовка.
        SecurityContextHolder.clearContext();
        // Вызов и проверки.
        Allure.step("Проверить отказ без аутентификации", () -> {
            equal("Сравнить код отказа с 401", 401,
                    assertThrows(BaseException.class, service::getCurrentUserId).getCode());
            equal("Проверить отсутствие разрешения", false, service.hasPermission(Permission.values()[0]));
        });
        when(authentication.getPrincipal()).thenReturn("anonymous");
        SecurityContextHolder.getContext().setAuthentication(authentication);
        Allure.step("Проверить отказ для principal без UserInfo", () ->
                equal("Сравнить код отказа с 401", 401,
                        assertThrows(BaseException.class, service::getCurrentUserInfo).getCode()));
    }
}
