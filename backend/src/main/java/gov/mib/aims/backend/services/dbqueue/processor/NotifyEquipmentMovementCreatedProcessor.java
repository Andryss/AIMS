package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.EquipmentMovementRepository;
import gov.mib.aims.backend.services.dbqueue.DbQueueProcessor;
import gov.mib.aims.backend.services.dbqueue.DbQueueSettings;
import gov.mib.aims.backend.services.notification.NotificationDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yoomoney.tech.dbqueue.api.TaskExecutionResult;

/** Уведомляет завхозов о новой заявке. */
@Slf4j
@Component
@RequiredArgsConstructor
@DbQueueSettings(NotifyEquipmentMovementCreatedPayload.QUEUE_NAME)
public class NotifyEquipmentMovementCreatedProcessor
        implements DbQueueProcessor<NotifyEquipmentMovementCreatedPayload> {
    private final EquipmentMovementRepository repository;
    private final NotificationDispatcher notifications;

    @Override
    public TaskExecutionResult execute(NotifyEquipmentMovementCreatedPayload payload) {
        long id = payload.getEquipmentMovementId();
        if (!repository.existsById(id)) {
            log.warn("EquipmentMovement {} not found for creation notification", id);
            return TaskExecutionResult.finish();
        }
        String message = "Создана новая заявка на оборудование №" + id;
        notifications.sendToRole(Role.STOREKEEPER, message, EntityType.EQUIPMENT_MOVEMENT, id);
        return TaskExecutionResult.finish();
    }
}
