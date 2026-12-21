package gov.mib.aims.backend.services.auth;

import gov.mib.aims.backend.entity.AppUserEntity;
import gov.mib.aims.backend.entity.RoleEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.SignInRequest;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.repository.RoleRepository;
import gov.mib.aims.backend.security.JwtService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Аутентификация и профиль пользователя")
@DisplayName("Тестирование класса AuthService")
class AuthServiceTest extends BaseFunctionalTest {
    @Mock private AppUserRepository appUserRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private CurrentUserService currentUserService;
    @Mock private Authentication authentication;
    @InjectMocks private AuthService service;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Верный пароль позволяет получить токен текущего пользователя")
    void signsIn() {
        // Подготовка данных и поведения зависимостей.
        AppUserEntity user = new AppUserEntity();
        user.setLogin("analyst");
        user.setPasswordHash("stored-password");
        when(appUserRepository.findByLogin("analyst")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "stored-password")).thenReturn(true);
        when(jwtService.generateToken("analyst")).thenReturn("access-token");
        // Вызов.
        var result = Allure.step("Выполнить вход пользователя analyst", () ->
                service.signIn(new SignInRequest().login("analyst").password("password")));
        // Проверки.
        equal("Сравнить полученный токен с выданным JWT-сервисом", "access-token", result.getAccessToken());
    }

    @Test
    @DisplayName("Неверный пароль отклоняется до выпуска токена")
    void rejectsPassword() {
        // Подготовка.
        AppUserEntity user = new AppUserEntity();
        user.setPasswordHash("stored-password");
        when(appUserRepository.findByLogin("analyst")).thenReturn(Optional.of(user));
        // Вызов.
        var error = Allure.step("Попытаться войти с неверным паролем", () -> assertThrows(BaseException.class,
                () -> service.signIn(new SignInRequest().login("analyst").password("wrong"))));
        // Проверки.
        equal("Сравнить код отказа с 401", 401, error.getCode());
        Allure.step("Проверить отсутствие выпуска JWT", () -> verifyNoInteractions(jwtService));
    }

    @Test
    @DisplayName("Профиль не возвращается при отсутствии аутентификации")
    void rejectsMissingAuthentication() {
        // Подготовка: зависимость идентичности вернула пользователя, но SecurityContext пуст.
        SecurityContextHolder.clearContext();
        when(currentUserService.getCurrentUserId()).thenReturn(7L);
        when(currentUserService.getCurrentLogin()).thenReturn("analyst");
        when(roleRepository.findAllByUserId(7L)).thenReturn(List.of());
        // Вызов.
        var error = Allure.step("Запросить профиль без Authentication", () ->
                assertThrows(BaseException.class, service::getAuthMe));
        // Проверки.
        equal("Сравнить код отказа с 401", 401, error.getCode());
        Allure.step("Проверить отсутствие проверки пароля и выпуска токена", () ->
                verifyNoInteractions(passwordEncoder, jwtService));
    }

    @Test
    @DisplayName("Профиль содержит роли и разрешения аутентифицированного пользователя")
    void returnsProfile() {
        // Подготовка.
        RoleEntity role = new RoleEntity();
        role.setName("ANALYST");
        when(currentUserService.getCurrentUserId()).thenReturn(7L);
        when(currentUserService.getCurrentLogin()).thenReturn("analyst");
        when(roleRepository.findAllByUserId(7L)).thenReturn(List.of(role));
        doReturn(List.of(new SimpleGrantedAuthority("INCIDENT_READ"))).when(authentication).getAuthorities();
        SecurityContextHolder.getContext().setAuthentication(authentication);
        // Вызов.
        var response = Allure.step("Получить профиль пользователя 7", service::getAuthMe);
        // Проверки.
        equal("Сравнить ID профиля с 7", 7L, response.getUserId());
        equal("Сравнить логин профиля с analyst", "analyst", response.getLogin());
        equal("Сравнить роли профиля с ANALYST", List.of("ANALYST"), response.getRoles());
        equal("Сравнить разрешения профиля с INCIDENT_READ", List.of("INCIDENT_READ"), response.getPermissions());
    }
}
