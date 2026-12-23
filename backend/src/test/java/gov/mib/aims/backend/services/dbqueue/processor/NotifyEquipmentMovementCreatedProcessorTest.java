package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.EquipmentMovementRepository;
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
@DisplayName("Тестирование класса NotifyEquipmentMovementCreatedProcessor")
public class NotifyEquipmentMovementCreatedProcessorTest extends BaseFunctionalTest {
    @Mock
    private EquipmentMovementRepository repository;

    @Mock
    private NotificationDispatcher notifications;

    @InjectMocks
    private NotifyEquipmentMovementCreatedProcessor processor;

    @ParameterizedTest(name = "{displayName}: заявка на оборудование существует={0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("Уведомление отправляется завхозам только для существующей записи")
    public void dispatchesExistingRequest(boolean exists) {
        // Подготовка данных и поведения зависимостей.
        when(repository.existsById(42L)).thenReturn(exists);
        NotifyEquipmentMovementCreatedPayload payload = new NotifyEquipmentMovementCreatedPayload(42L);

        // Выполнение действия.
        TaskExecutionResult result = Allure.step("Обработать уведомление о создании записи 42",
                () -> processor.execute(payload));

        // Проверка завершения задачи, роли получателей, сообщения и ссылки на карточку.
        equal("Сравнить результат обработки с завершением задачи",
                TaskExecutionResult.finish().getActionType(), result.getActionType());
        Allure.step("Проверить роль получателей и сообщение уведомления", () -> {
            if (exists) {
                verify(notifications).sendToRole(Role.STOREKEEPER,
                        "Создана новая заявка на оборудование №42", EntityType.EQUIPMENT_MOVEMENT, 42L);
                verifyNoMoreInteractions(notifications);
            } else {
                verifyNoInteractions(notifications);
            }
        });
    }
}
