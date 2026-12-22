package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.entity.EquipmentMovementItemEntity;
import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.entity.TenderParticipantEntity;
import gov.mib.aims.backend.model.EquipmentMovementOperation;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.TenderParticipantStatus;
import gov.mib.aims.backend.model.TenderStatus;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.repository.EquipmentMovementRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.repository.TenderParticipantRepository;
import gov.mib.aims.backend.repository.TenderRepository;
import gov.mib.aims.e2e.E2EFixtures.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Изолированные предусловия склада и закупок; проверяемые операции выполняются браузером. */
@RequiredArgsConstructor
@Transactional
public class EquipmentProcurementFixtures {
    private final EquipmentRepository equipment;
    private final EquipmentMovementRepository movements;
    private final EquipmentMovementItemRepository movementItems;
    private final TenderRepository tenders;
    private final TenderParticipantRepository participants;

    public EquipmentEntity availableEquipment(String model, String serial) {
        EquipmentEntity item = new EquipmentEntity();
        item.setType(EquipmentType.NEURALYZER);
        item.setModel(model);
        item.setSerialNumber(serial);
        item.setStatus(EquipmentStatus.AVAILABLE);
        return equipment.saveAndFlush(item);
    }

    public EquipmentMovementEntity pendingIssue(long incidentId, Account author) {
        EquipmentMovementEntity movement = new EquipmentMovementEntity();
        movement.setOperation(EquipmentMovementOperation.ISSUE);
        movement.setStatus(EquipmentMovementStatus.PENDING);
        movement.setIncidentId(incidentId);
        movement.setEquipmentType(EquipmentType.NEURALYZER);
        movement.setQuantity(1);
        movement.setCreatedByUserId(author.id());
        movement.setComment("Оборудование для выезда оперативной группы");
        return movements.saveAndFlush(movement);
    }

    public TenderEntity tender(Account author, EquipmentType type, int quantity, TenderStatus status) {
        TenderEntity tender = new TenderEntity();
        tender.setEquipmentType(type);
        tender.setQuantity(quantity);
        tender.setStatus(status);
        tender.setConditions("Закупка для общего склада");
        tender.setCreatedByUserId(author.id());
        tender.setUpdatedAt(Instant.now());
        return tenders.saveAndFlush(tender);
    }

    public TenderParticipantEntity participant(long tenderId, Account author, String name, String proposal) {
        TenderParticipantEntity participant = new TenderParticipantEntity();
        participant.setTenderId(tenderId);
        participant.setName(name);
        participant.setProposal(proposal);
        participant.setStatus(TenderParticipantStatus.PARTICIPATING);
        participant.setCreatedByUserId(author.id());
        participant.setUpdatedAt(Instant.now());
        return participants.saveAndFlush(participant);
    }

    public EquipmentEntity equipmentBySerial(String serial) {
        return equipment.findAll().stream().filter(item -> serial.equals(item.getSerialNumber()))
                .findFirst().orElseThrow();
    }

    public EquipmentMovementEntity movement(long id) {
        return movements.findById(id).orElseThrow();
    }

    public List<Long> movementEquipmentIds(long id) {
        return movementItems.findAllByMovementIdInOrderByIdAsc(List.of(id)).stream()
                .map(EquipmentMovementItemEntity::getEquipmentItemId).toList();
    }

    public TenderEntity tender(long id) {
        return tenders.findById(id).orElseThrow();
    }

    public List<TenderParticipantEntity> participants(long tenderId) {
        return participants.findByTenderIdOrderByCreatedAtAscIdAsc(tenderId);
    }
}
