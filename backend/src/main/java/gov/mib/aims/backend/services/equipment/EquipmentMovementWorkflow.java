package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.entity.EquipmentMovementItemEntity;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.generated.model.EquipmentHistoryEventApi;
import gov.mib.aims.backend.generated.model.EquipmentHistorySnapshot;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.EquipmentMovementOperation;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.EquipmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;

/**
 * Переходы заявки и атомарная передача оборудования в транзакции сервиса.
 */
@Component
@RequiredArgsConstructor
public class EquipmentMovementWorkflow {

    private final CurrentUserService currentUserService;
    private final AppUserRepository userRepository;
    private final EquipmentMovementItemRepository itemRepository;
    private final EquipmentMovementItems items;
    private final EntityHistoryService historyService;
    private final EquipmentMapper equipmentMapper;
    private final ChronoService chronoService;

    /**
     * Проверяет переход и права, затем применяет изменение в транзакции сервиса.
     */
    public EquipmentMovementEntity changeStatus(EquipmentMovementEntity movement, EquipmentMovementStatus target,
                                                String comment, Long recipientUserId, List<Long> equipmentIds) {
        EquipmentMovementStatus from = movement.getStatus();
        boolean termination = target == EquipmentMovementStatus.CANCELLED || target == EquipmentMovementStatus.REJECTED;
        boolean allowed = (from == EquipmentMovementStatus.PENDING
                && (target == EquipmentMovementStatus.PROCESSING || termination))
                || (from == EquipmentMovementStatus.PROCESSING
                && (target == EquipmentMovementStatus.COMPLETED || termination));
        if (!allowed) {
            throw Errors.validationError("Недопустимый переход статуса заявки на движение оборудования");
        }

        assertActor(movement, target);
        assertComment(target, comment);
        if (target == EquipmentMovementStatus.COMPLETED
                && movement.getOperation() == EquipmentMovementOperation.ISSUE) {
            if (recipientUserId == null) {
                throw Errors.validationError("Выберите получателя оборудования");
            }
            if (!userRepository.existsById(recipientUserId)) {
                throw Errors.userNotFound();
            }
            movement.setResponsibleUserId(recipientUserId);
        } else if (recipientUserId != null || !CollectionUtils.isEmpty(equipmentIds)) {
            throw Errors.validationError("Получатель и экземпляры указываются только при выполнении выдачи");
        }
        if (target == EquipmentMovementStatus.COMPLETED) {
            complete(movement, equipmentIds);
        } else {
            movement.setStatus(target);
        }
        return movement;
    }

    private void assertActor(EquipmentMovementEntity movement, EquipmentMovementStatus target) {
        boolean storekeeper = currentUserService.hasAnyRole(Role.STOREKEEPER, Role.ADMIN);
        boolean author = movement.getCreatedByUserId().equals(currentUserService.getCurrentUserId());
        if (!storekeeper && (target != EquipmentMovementStatus.CANCELLED || !author)) {
            throw Errors.accessDenied();
        }
    }

    private void assertComment(EquipmentMovementStatus target, String comment) {
        if ((target == EquipmentMovementStatus.CANCELLED || target == EquipmentMovementStatus.REJECTED)
                && (comment == null || comment.isBlank())) {
            throw Errors.validationError("Укажите причину отмены или отклонения заявки");
        }
    }

    private void complete(EquipmentMovementEntity movement, List<Long> selected) {
        boolean issue = movement.getOperation() == EquipmentMovementOperation.ISSUE;
        List<Long> ids;
        if (issue) {
            if (selected == null || selected.size() != movement.getQuantity()) {
                throw Errors.validationError("Количество экземпляров должно соответствовать заявке");
            }
            ids = selected;
        } else {
            ids = itemRepository.findAllByMovementIdInOrderByIdAsc(List.of(movement.getId())).stream()
                    .map(EquipmentMovementItemEntity::getEquipmentItemId).toList();
        }
        List<EquipmentEntity> equipment = items.lock(ids);
        if (issue && equipment.stream().anyMatch(item -> item.getType() != movement.getEquipmentType())) {
            throw Errors.validationError("Тип выбранного оборудования должен соответствовать заявке");
        }

        for (EquipmentEntity item : equipment) {
            if (issue ? item.getStatus() != EquipmentStatus.AVAILABLE
                    : item.getStatus() != EquipmentStatus.ISSUED
                    || !Objects.equals(item.getHolderUserId(), movement.getResponsibleUserId())
                    || !Objects.equals(item.getCurrentIssueMovementId(), movement.getSourceIssueMovementId())) {
                throw Errors.equipmentConflict("Экземпляр №" + item.getId()
                        + " больше недоступен для этой операции. Обновите сведения об оборудовании");
            }
        }

        if (issue) {
            items.save(movement.getId(), ids);
        }
        movement.setStatus(EquipmentMovementStatus.COMPLETED);
        movement.setCompletedAt(chronoService.now());

        for (EquipmentEntity item : equipment) {
            item.setStatus(issue ? EquipmentStatus.ISSUED : EquipmentStatus.AVAILABLE);
            item.setHolderUserId(issue ? movement.getResponsibleUserId() : null);
            item.setCurrentIssueMovementId(issue ? movement.getId() : null);

            historyService.recordChange(EntityType.EQUIPMENT, item.getId(), new EquipmentHistorySnapshot()
                    .event(issue ? EquipmentHistoryEventApi.ISSUED : EquipmentHistoryEventApi.RETURNED)
                    .movementId(movement.getId()).equipment(equipmentMapper.toResponse(item)));
        }
    }
}
