package gov.mib.aims.backend.services.notification;

import gov.mib.aims.backend.entity.AppUserEntity;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с уведомлениями")
@DisplayName("Тестирование класса NotificationDispatcher")
class NotificationDispatcherTest extends BaseFunctionalTest {
    @Mock private NotificationService notifications;
    @Mock private AppUserRepository users;
    @InjectMocks private NotificationDispatcher dispatcher;

    @Test
    @DisplayName("Доставка удаляет повторы и пропускает отсутствующих получателей")
    void deduplicatesRecipients() {
        // Подготовка списка получателей с повторами и отсутствующими идентификаторами.
        var ids = Arrays.asList(7L, null, 8L, 7L);
        snapshot("Получатели", ids);
        // Действие.
        Allure.step("Доставить выбранным получателям", () -> dispatcher.sendToUsers(ids, "Готово", EntityType.INCIDENT, 42L));
        // Проверка точного набора доставок.
        var recipients = org.mockito.ArgumentCaptor.forClass(Long.class);
        verify(notifications, times(2)).send(recipients.capture(), eq("Готово"), eq(List.of("INCIDENT:42")));
        equal("Сравнить получателей без повторов с ожидаемым результатом", List.of(7L, 8L), recipients.getAllValues());
        verifyNoMoreInteractions(notifications);
        verifyNoInteractions(users);
    }

    @Test
    @DisplayName("Пустые списки не доставляются, роль раскрывается в пользователей")
    void resolvesRoleRecipients() {
        // Подготовка пустых списков.
        // Действие.
        Allure.step("Пропустить пустые списки получателей", () -> {
            dispatcher.sendToUsers(null, "Готово", EntityType.INCIDENT, 42L);
            dispatcher.sendToUsers(List.of(), "Готово", EntityType.INCIDENT, 42L);
        });
        // Проверка отсутствия доставки.
        verifyNoInteractions(notifications, users);
        // Подготовка роли и действие.
        when(users.findAllByRoleName(Role.AGENT.getCode())).thenReturn(List.of(
                AppUserEntity.builder().id(7L).build(), AppUserEntity.builder().id(8L).build()));
        Allure.step("Доставить агентам", () -> dispatcher.sendToRole(Role.AGENT, "Готово", EntityType.INCIDENT, 42L));
        // Проверка всех получателей выбранной роли, текста и ссылки.
        ArgumentCaptor<Long> recipients = ArgumentCaptor.forClass(Long.class);
        Allure.step("Проверить доставку каждому пользователю выбранной роли", () -> {
            verify(users).findAllByRoleName(Role.AGENT.getCode());
            verify(notifications, times(2)).send(recipients.capture(), eq("Готово"), eq(List.of("INCIDENT:42")));
            verifyNoMoreInteractions(users, notifications);
        });
        equal("Сравнить получателей роли с ожидаемым результатом", List.of(7L, 8L), recipients.getAllValues());
    }
}
