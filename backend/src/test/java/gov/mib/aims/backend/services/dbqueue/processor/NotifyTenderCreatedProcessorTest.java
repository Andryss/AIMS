package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.TenderRepository;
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
@DisplayName("Тестирование класса NotifyTenderCreatedProcessor")
public class NotifyTenderCreatedProcessorTest extends BaseFunctionalTest {
    @Mock
    private TenderRepository repository;

    @Mock
    private NotificationDispatcher notifications;

    @InjectMocks
    private NotifyTenderCreatedProcessor processor;

    @ParameterizedTest(name = "{displayName}: тендер существует={0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("Уведомление отправляется менеджерам закупок только для существующей записи")
    public void dispatchesExistingRequest(boolean exists) {
        // Подготовка данных и поведения зависимостей.
        when(repository.existsById(42L)).thenReturn(exists);
        NotifyTenderCreatedPayload payload = new NotifyTenderCreatedPayload(42L);

        // Выполнение действия.
        TaskExecutionResult result = Allure.step("Обработать уведомление о создании записи 42",
                () -> processor.execute(payload));

        // Проверка завершения задачи, роли получателей, сообщения и ссылки на карточку.
        equal("Сравнить результат обработки с завершением задачи",
                TaskExecutionResult.finish().getActionType(), result.getActionType());
        Allure.step("Проверить роль получателей и сообщение уведомления", () -> {
            if (exists) {
                verify(notifications).sendToRole(Role.TENDER_MANAGER,
                        "Создан новый тендер №42", EntityType.TENDER, 42L);
                verifyNoMoreInteractions(notifications);
            } else {
                verifyNoInteractions(notifications);
            }
        });
    }
}
