package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.DetentionRequestRepository;
import gov.mib.aims.backend.services.notification.NotificationDispatcher;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import ru.yoomoney.tech.dbqueue.api.TaskExecutionResult;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@Feature("Асинхронные уведомления")
@DisplayName("Тестирование класса NotifyDetentionRequestCreatedProcessor")
public class NotifyDetentionRequestCreatedProcessorTest extends BaseFunctionalTest {
    @Mock
    private DetentionRequestRepository repository;

    @Mock
    private NotificationDispatcher notifications;

    @InjectMocks
    private NotifyDetentionRequestCreatedProcessor processor;

    @ParameterizedTest(name = "{displayName}: заявка на заключение существует={0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("Уведомление отправляется тюремным надзирателям только для существующей записи")
    public void dispatchesExistingRequest(boolean exists) {
        // Подготовка данных и поведения зависимостей.
        when(repository.existsById(42L)).thenReturn(exists);
        NotifyDetentionRequestCreatedPayload payload = new NotifyDetentionRequestCreatedPayload(42L);

        // Выполнение действия.
        TaskExecutionResult result = Allure.step("Обработать уведомление о создании записи 42",
                () -> processor.execute(payload));

        // Проверка завершения задачи, роли получателей, сообщения и ссылки на карточку.
        equal("Сравнить результат обработки с завершением задачи",
                TaskExecutionResult.finish().getActionType(), result.getActionType());
        Allure.step("Проверить роль получателей и сообщение уведомления", () -> {
            if (exists) {
                verify(notifications).sendToRole(Role.PRISON_GUARD,
                        "Создана новая заявка на заключение №42", EntityType.DETENTION_REQUEST, 42L);
                verifyNoMoreInteractions(notifications);
            } else {
                verifyNoInteractions(notifications);
            }
        });
    }
}
