package gov.mib.aims.backend.services.notification;

import gov.mib.aims.backend.entity.NotificationEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.NotificationRecord;
import gov.mib.aims.backend.repository.NotificationRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.mapping.NotificationMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с уведомлениями")
@DisplayName("Тестирование класса NotificationServiceImpl")
class NotificationServiceImplTest extends BaseFunctionalTest {
    @Mock private ChronoService time;
    @Mock private NotificationRepository notifications;
    @Mock private NotificationMapper mapper;
    @Mock private CurrentUserService currentUser;
    @InjectMocks private NotificationServiceImpl service;
    private final java.time.Instant now = java.time.Instant.parse("2026-11-24T09:00:00Z");

    @Test
    @DisplayName("Новое уведомление сохраняется непрочитанным с очищенным сообщением и ссылками")
    void sendsNotification() {
        // Подготовка данных доставки.
        when(time.now()).thenReturn(now);
        when(notifications.save(any())).thenAnswer(call -> call.getArgument(0));
        var mapped = new NotificationRecord(1L, "Готово", List.of("INCIDENT:42"), false, null, now);
        when(mapper.toRecord(any())).thenReturn(mapped);
        snapshot("Ссылки уведомления", List.of("INCIDENT:42"));
        // Действие.
        var response = Allure.step("Отправить уведомление", () -> service.send(7L, "  Готово  ", List.of("INCIDENT:42")));
        // Проверка сохранённой записи и результата.
        var captured = org.mockito.ArgumentCaptor.forClass(NotificationEntity.class);
        verify(notifications).save(captured.capture());
        equal("Сравнить получателя с ожидаемым результатом", 7L, captured.getValue().getRecipientUserId());
        equal("Сравнить текст с ожидаемым результатом", "Готово", captured.getValue().getMessage());
        equal("Сравнить ссылки с ожидаемым результатом", List.of("INCIDENT:42"), captured.getValue().getRelatedEntities());
        equal("Сравнить время создания с ожидаемым результатом", now, captured.getValue().getCreatedAt());
        equal("Проверить отсутствие времени прочтения уведомления", null, captured.getValue().getReadAt());
        equal("Сравнить ответ доставки с ожидаемым результатом", mapped, response);
    }

    @Test
    @DisplayName("Неполный запрос и неверная ссылка отклоняются до сохранения")
    void rejectsInvalidNotification() {
        // Подготовка некорректных входных данных.
        snapshot("Неверная ссылка", "not-a-reference");
        // Действие.
        var absentRecipient = Allure.step("Отправить без получателя", () -> assertThrows(BaseException.class,
                () -> service.send(null, "Текст", null)));
        var absentMessage = Allure.step("Отправить пустой текст", () -> assertThrows(BaseException.class,
                () -> service.send(7L, " ", null)));
        var invalidRef = Allure.step("Отправить неверную ссылку", () -> assertThrows(BaseException.class,
                () -> service.send(7L, "Текст", List.of("not-a-reference"))));
        // Проверка отказов без побочных эффектов.
        equal("Сравнить код отсутствующего получателя с ожидаемым результатом", 400, absentRecipient.getCode());
        equal("Сравнить код пустого сообщения с ожидаемым результатом", 400, absentMessage.getCode());
        equal("Сравнить код неверной ссылки с ожидаемым результатом", 400, invalidRef.getCode());
        verifyNoInteractions(notifications, mapper, time);
    }

    @Test
    @DisplayName("Список и счётчик ограничены текущим пользователем")
    void listsCurrentUsersNotifications() {
        // Подготовка страницы текущего пользователя.
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        var entity = NotificationEntity.builder().id(1L).build();
        var mapped = new NotificationRecord(1L, "Текст", List.of(), false, null, now);
        when(notifications.findByRecipientUserIdOrderByCreatedAtDesc(7L, PageRequest.of(1, 5)))
                .thenReturn(new PageImpl<>(List.of(entity), PageRequest.of(1, 5), 6));
        when(mapper.toRecord(entity)).thenReturn(mapped);
        when(notifications.countByRecipientUserIdAndReadAtIsNull(7L)).thenReturn(3L);
        // Действие.
        var page = Allure.step("Получить страницу уведомлений", () -> service.listForCurrentUser(1, 5));
        var unread = Allure.step("Посчитать непрочитанные уведомления", service::countUnreadForCurrentUser);
        // Проверка результатов и пагинации.
        equal("Сравнить страницу уведомлений с ожидаемым результатом", List.of(mapped), page.getContent());
        equal("Сравнить общее число уведомлений с ожидаемым результатом", 6L, page.getTotalElements());
        equal("Сравнить число непрочитанных уведомлений с ожидаемым результатом", 3L, unread);
    }

    @Test
    @DisplayName("Прочтение сохраняет время один раз и повторно не записывается")
    void marksReadIdempotently() {
        // Подготовка непрочитанного уведомления.
        var entity = NotificationEntity.builder().id(1L).recipientUserId(7L).build();
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        when(notifications.findByIdAndRecipientUserIdForUpdate(1L, 7L)).thenReturn(Optional.of(entity));
        when(time.now()).thenReturn(now);
        snapshot("Непрочитанное уведомление", entity);
        // Действие.
        Allure.step("Прочитать уведомление дважды", () -> { service.markAsRead(1L); service.markAsRead(1L); });
        // Проверка сохранения времени без повторной записи.
        equal("Сравнить время прочтения с ожидаемым результатом", now, entity.getReadAt());
        verify(notifications, times(1)).save(entity);
        verify(time, times(1)).now();
    }

    @Test
    @DisplayName("Чужое или отсутствующее уведомление не помечается прочитанным")
    void rejectsMissingRead() {
        // Подготовка текущего пользователя без доступного уведомления.
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        // Действие.
        var missing = Allure.step("Прочитать недоступное уведомление", () -> assertThrows(BaseException.class,
                () -> service.markAsRead(99L)));
        var absent = Allure.step("Прочитать без идентификатора", () -> assertThrows(BaseException.class,
                () -> service.markAsRead(null)));
        // Проверка отказов и отсутствия записи.
        equal("Сравнить причину отсутствия уведомления с ожидаемым результатом", "notification.not_found", missing.getMessage());
        equal("Сравнить код отсутствующего идентификатора с ожидаемым результатом", 400, absent.getCode());
        verify(notifications, never()).save(any());
        verifyNoInteractions(time, mapper);
    }
}
