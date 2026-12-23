package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.services.dbqueue.QueuePayload;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Данные задачи уведомления о новой заявке. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotifyEquipmentMovementCreatedPayload extends QueuePayload {
    public static final String QUEUE_NAME = "NOTIFY_EQUIPMENT_MOVEMENT_CREATED";
    private long equipmentMovementId;
}
