package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.generated.model.ChangeEquipmentMovementStatusRequest;
import gov.mib.aims.backend.generated.model.EquipmentMovementHistoryListResponse;
import gov.mib.aims.backend.generated.model.EquipmentMovementHistorySnapshot;
import gov.mib.aims.backend.generated.model.EquipmentMovementListResponse;
import gov.mib.aims.backend.generated.model.EquipmentMovementOperationApi;
import gov.mib.aims.backend.generated.model.EquipmentMovementResponse;
import gov.mib.aims.backend.generated.model.EquipmentMovementStatusApi;
import gov.mib.aims.backend.generated.model.SaveEquipmentMovementRequest;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.EquipmentMovementOperation;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.repository.EquipmentMovementRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyEquipmentMovementCreatedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyEquipmentMovementCreatedProcessor;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.EquipmentMovementMapper;
import gov.mib.aims.backend.services.query.PageParameters;
import gov.mib.aims.backend.services.validation.TextNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;

/**
 * Учет заявок и независимых снимков их состояния.
 */
@Service
@RequiredArgsConstructor
public class EquipmentMovementServiceImpl implements EquipmentMovementService {

    private final DbQueueService dbQueueService;
    private final EquipmentMovementRepository movementRepository;
    private final EquipmentMovementItemRepository itemRepository;
    private final EquipmentMovementItems items;
    private final IncidentRepository incidentRepository;
    private final CurrentUserService currentUserService;
    private final HistoryReader historyReader;
    private final EntityHistoryService historyService;
    private final EquipmentMovementResponseAssembler responseAssembler;
    private final EquipmentMovementMapper mapper;
    private final EquipmentMovementWorkflow workflow;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementListResponse list(Long incidentId, Long responsibleUserId,
                                             EquipmentMovementStatusApi status, EquipmentMovementOperationApi operation,
                                             Long equipmentId, int page, int size) {
        var result = movementRepository.search(incidentId, responsibleUserId, status == null ? null : status.name(),
                operation == null ? null : operation.name(), equipmentId,
                PageParameters.of(page, size).toPageable());

        return mapper.toListResponse(result, responseAssembler.toResponses(result.getContent()));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementResponse create(SaveEquipmentMovementRequest request) {
        assertIncidentOpen(request.getIncidentId());
        EquipmentMovementEntity entity = new EquipmentMovementEntity();
        entity.setOperation(EquipmentMovementOperation.valueOf(request.getOperation().name()));
        entity.setStatus(EquipmentMovementStatus.PENDING);
        entity.setIncidentId(request.getIncidentId());
        entity.setSourceIssueMovementId(request.getSourceIssueMovementId());
        entity.setCreatedByUserId(currentUserService.getCurrentUserId());
        applyChanges(entity, request);

        movementRepository.saveAndFlush(entity);
        if (entity.getOperation() == EquipmentMovementOperation.RETURN) {
            items.save(entity.getId(), request.getEquipmentIds());
        }

        EquipmentMovementResponse response = recordChange(entity, null);
        dbQueueService.produceTask(NotifyEquipmentMovementCreatedProcessor.class,
                new NotifyEquipmentMovementCreatedPayload(entity.getId()));
        return response;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementResponse update(Long id, SaveEquipmentMovementRequest request) {
        EquipmentMovementEntity entity = getMutableMovement(id);
        assertEditable(entity);

        if (!entity.getIncidentId().equals(request.getIncidentId())
                || !entity.getOperation().name().equals(request.getOperation().name())
                || !Objects.equals(entity.getSourceIssueMovementId(), request.getSourceIssueMovementId())) {
            throw Errors.validationError("Операция, инцидент и исходная выдача заявки не изменяются");
        }

        applyChanges(entity, request);

        if (entity.getOperation() == EquipmentMovementOperation.RETURN) {
            itemRepository.deleteByMovementId(id);
            items.save(id, request.getEquipmentIds());
        }

        return recordChange(entity, null);
    }

    private void applyChanges(EquipmentMovementEntity entity, SaveEquipmentMovementRequest request) {
        if (request.getOperation() == EquipmentMovementOperationApi.ISSUE) {
            if (request.getEquipmentType() == null || request.getQuantity() == null || request.getQuantity() < 1) {
                throw Errors.validationError("Укажите тип оборудования и целое положительное количество");
            }
            if (request.getSourceIssueMovementId() != null
                    || !CollectionUtils.isEmpty(request.getEquipmentIds())) {
                throw Errors.validationError("При создании заявки на выдачу укажите только тип и количество");
            }
            entity.setEquipmentType(EquipmentType.valueOf(request.getEquipmentType().name()));
            entity.setQuantity(request.getQuantity());
        } else {
            if (request.getEquipmentType() != null || request.getQuantity() != null) {
                throw Errors.validationError("Для возврата укажите экземпляры из исходной выдачи");
            }
            List<EquipmentEntity> equipment = items.lock(request.getEquipmentIds());
            EquipmentMovementEntity issue = validateReturn(request, equipment);
            entity.setEquipmentType(issue.getEquipmentType());
            entity.setQuantity(equipment.size());
            entity.setResponsibleUserId(issue.getResponsibleUserId());
        }
        entity.setComment(TextNormalizer.optional(request.getComment()));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementResponse changeStatus(Long id, ChangeEquipmentMovementStatusRequest request) {
        EquipmentMovementEntity entity = getMutableMovement(id);
        String comment = TextNormalizer.optional(request.getComment());
        workflow.changeStatus(entity, EquipmentMovementStatus.valueOf(request.getStatus().name()), comment,
                request.getRecipientUserId(), request.getEquipmentIds());

        return recordChange(entity, comment);
    }

    private EquipmentMovementEntity validateReturn(SaveEquipmentMovementRequest request,
                                                    List<EquipmentEntity> equipment) {
        if (request.getSourceIssueMovementId() == null) {
            throw Errors.validationError("Для возврата требуется исходная выдача");
        }

        EquipmentMovementEntity issue = movementRepository.findById(request.getSourceIssueMovementId())
                .orElseThrow(Errors::equipmentMovementNotFound);
        if (issue.getOperation() != EquipmentMovementOperation.ISSUE
                || issue.getStatus() != EquipmentMovementStatus.COMPLETED
                || !issue.getIncidentId().equals(request.getIncidentId())) {
            throw Errors.validationError("Возврат должен соответствовать выполненной выдаче по этому инциденту");
        }

        if (equipment.stream().anyMatch(item -> item.getStatus() != EquipmentStatus.ISSUED
                || !Objects.equals(item.getCurrentIssueMovementId(), issue.getId())
                || !Objects.equals(item.getHolderUserId(), issue.getResponsibleUserId()))) {
            throw Errors.equipmentConflict("Выбранное оборудование не числится по исходной выдаче");
        }
        return issue;
    }

    private void assertIncidentOpen(Long id) {
        var incident = incidentRepository.findByIdForUpdate(id).orElseThrow(Errors::incidentNotFound);
        if (incident.getStatus() == IncidentStatus.EXECUTION_COMPLETED) {
            throw Errors.equipmentConflict("Движение оборудования недоступно для завершенного инцидента");
        }
    }

    private EquipmentMovementEntity getMutableMovement(Long id) {
        // Общий порядок: инцидент, заявка, затем экземпляры оборудования по id.
        Long incidentId = movementRepository.findIncidentIdById(id)
                .orElseThrow(Errors::equipmentMovementNotFound);
        assertIncidentOpen(incidentId);

        return movementRepository.findByIdForUpdate(id).orElseThrow(Errors::equipmentMovementNotFound);
    }

    private void assertEditable(EquipmentMovementEntity entity) {
        boolean processing = entity.getStatus() == EquipmentMovementStatus.PROCESSING;
        boolean author = entity.getCreatedByUserId().equals(currentUserService.getCurrentUserId());
        if ((processing || !author) && !currentUserService.hasAnyRole(Role.STOREKEEPER, Role.ADMIN)) {
            throw Errors.accessDenied();
        }
        if (!processing && entity.getStatus() != EquipmentMovementStatus.PENDING) {
            throw Errors.validationError("Изменять можно только заявки в статусе «В ожидании» или «Обрабатывается»");
        }
    }

    private EquipmentMovementResponse recordChange(EquipmentMovementEntity entity, String comment) {
        EquipmentMovementResponse response = responseAssembler.toResponse(entity);

        historyService.recordChange(EntityType.EQUIPMENT_MOVEMENT, entity.getId(),
                new EquipmentMovementHistorySnapshot().movement(response).transitionComment(comment));

        return response;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementResponse getById(Long id) {
        return responseAssembler.toResponse(movementRepository.findById(id)
                .orElseThrow(Errors::equipmentMovementNotFound));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public EquipmentMovementHistoryListResponse listHistory(Long id, int page, int size) {
        if (!movementRepository.existsById(id)) {
            throw Errors.equipmentMovementNotFound();
        }

        var result = historyReader.read(EntityType.EQUIPMENT_MOVEMENT, id, page, size,
                EquipmentMovementHistorySnapshot.class);

        return mapper.toHistoryListResponse(result);
    }
}
