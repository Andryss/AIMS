package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.TenderRepository;
import gov.mib.aims.backend.services.dbqueue.DbQueueProcessor;
import gov.mib.aims.backend.services.dbqueue.DbQueueSettings;
import gov.mib.aims.backend.services.notification.NotificationDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yoomoney.tech.dbqueue.api.TaskExecutionResult;

/** Уведомляет менеджеров закупок о новой заявке. */
@Slf4j
@Component
@RequiredArgsConstructor
@DbQueueSettings(NotifyTenderCreatedPayload.QUEUE_NAME)
public class NotifyTenderCreatedProcessor implements DbQueueProcessor<NotifyTenderCreatedPayload> {
    private final TenderRepository repository;
    private final NotificationDispatcher notifications;

    @Override
    public TaskExecutionResult execute(NotifyTenderCreatedPayload payload) {
        long id = payload.getTenderId();
        if (!repository.existsById(id)) {
            log.warn("Tender {} not found for creation notification", id);
            return TaskExecutionResult.finish();
        }
        String message = "Создан новый тендер №" + id;
        notifications.sendToRole(Role.TENDER_MANAGER, message, EntityType.TENDER, id);
        return TaskExecutionResult.finish();
    }
}
