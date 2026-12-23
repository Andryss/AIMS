package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.DetentionRequestRepository;
import gov.mib.aims.backend.services.dbqueue.DbQueueProcessor;
import gov.mib.aims.backend.services.dbqueue.DbQueueSettings;
import gov.mib.aims.backend.services.notification.NotificationDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yoomoney.tech.dbqueue.api.TaskExecutionResult;

/** Уведомляет тюремных надзирателей о новой заявке. */
@Slf4j
@Component
@RequiredArgsConstructor
@DbQueueSettings(NotifyDetentionRequestCreatedPayload.QUEUE_NAME)
public class NotifyDetentionRequestCreatedProcessor implements DbQueueProcessor<NotifyDetentionRequestCreatedPayload> {
    private final DetentionRequestRepository repository;
    private final NotificationDispatcher notifications;

    @Override
    public TaskExecutionResult execute(NotifyDetentionRequestCreatedPayload payload) {
        long id = payload.getDetentionRequestId();
        if (!repository.existsById(id)) {
            log.warn("DetentionRequest {} not found for creation notification", id);
            return TaskExecutionResult.finish();
        }
        String message = "Создана новая заявка на заключение №" + id;
        notifications.sendToRole(Role.PRISON_GUARD, message, EntityType.DETENTION_REQUEST, id);
        return TaskExecutionResult.finish();
    }
}
