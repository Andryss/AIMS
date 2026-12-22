package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.DetentionRequestEntity;
import gov.mib.aims.backend.entity.EntityHistoryEntity;
import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.generated.model.DetentionRequestHistorySnapshot;
import gov.mib.aims.backend.generated.model.EquipmentHistoryEventApi;
import gov.mib.aims.backend.generated.model.EquipmentHistorySnapshot;
import gov.mib.aims.backend.model.DetentionRequestStatus;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.EquipmentStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.DetentionRequestRepository;
import gov.mib.aims.backend.repository.EntityHistoryRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.mapping.DetentionRequestMapper;
import gov.mib.aims.backend.services.mapping.EquipmentMapper;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
import gov.mib.aims.e2e.E2EFixtures.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Минимальные реальные сущности и доменные снимки, видимые HTTP-запросам после коммита. */
@Transactional
@RequiredArgsConstructor
public class AnalyticsBusinessFixtures {
    private final IncidentRepository incidents;
    private final EquipmentRepository equipment;
    private final DetentionRequestRepository detentions;
    private final EntityHistoryRepository history;
    private final IncidentSnapshotMapper incidentSnapshots;
    private final EquipmentMapper equipmentMapper;
    private final DetentionRequestMapper detentionMapper;
    private final ObjectMapperWrapper mapper;

    public record IncidentPeriod(long incidentId, Instant from, Instant to, Instant registeredAt) { }
    public record Custody(long incidentId, long requestId, int durationDays) { }

    /** Один незавершённый инцидент в отдельном прошедшем часовом интервале. */
    public IncidentPeriod incidentPeriod(Account operator) {
        Instant from = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.DAYS);
        Instant registeredAt = from.plus(30, ChronoUnit.MINUTES);
        IncidentEntity incident = incident(operator, registeredAt, IncidentStatus.DRAFT);
        return new IncidentPeriod(incident.getId(), from, from.plus(1, ChronoUnit.HOURS), registeredAt);
    }

    /** Два нейралайзера и один нейтрализатор: исходные точные остатки 2 и 1. */
    public void inventory(Account author) {
        registerEquipment(EquipmentType.NEURALYZER, "E2E-NR-1", author);
        registerEquipment(EquipmentType.NEURALYZER, "E2E-NR-2", author);
        registerEquipment(EquipmentType.NEUTRALIZER, "E2E-NT-1", author);
    }

    /** Единственная заявка на семь суток под стражей у собственного инцидента. */
    public Custody custody(Account author, long alienId) {
        Instant admittedAt = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        IncidentEntity incident = incident(author, admittedAt.minus(1, ChronoUnit.HOURS), IncidentStatus.EXECUTING);
        DetentionRequestEntity request = new DetentionRequestEntity();
        request.setIncidentId(incident.getId());
        request.setSubjectName("Субъект аналитики E2E");
        request.setSubjectDescription("Данные основного сценария заключения");
        request.setAlienId(alienId);
        request.setDurationDays(7);
        request.setStatus(DetentionRequestStatus.IN_CUSTODY);
        request.setCreatedByUserId(author.id());
        request.setReviewedByUserId(author.id());
        request.setUpdatedAt(admittedAt);
        request.setAdmittedAt(admittedAt);
        detentions.saveAndFlush(request);
        record(EntityType.DETENTION_REQUEST, request.getId(), admittedAt, author,
                new DetentionRequestHistorySnapshot().request(detentionMapper.toResponse(request)));
        return new Custody(incident.getId(), request.getId(), request.getDurationDays());
    }

    private IncidentEntity incident(Account author, Instant at, IncidentStatus status) {
        LocalDateTime utc = LocalDateTime.ofInstant(at, ZoneOffset.UTC);
        IncidentEntity incident = incidents.saveAndFlush(IncidentEntity.builder()
                .status(status).eventType(IncidentEventType.CONTACT_SUSPECT)
                .location("Полигон аналитики E2E").description("Контрольный инцидент аналитики")
                .detectedAt(utc).createdAt(utc).updatedAt(utc).createdByUserId(author.id())
                .attachmentFileIds(List.of()).build());
        record(EntityType.INCIDENT, incident.getId(), at, author, incidentSnapshots.toStorage(incident));
        return incident;
    }

    private void registerEquipment(EquipmentType type, String serial, Account author) {
        EquipmentEntity item = new EquipmentEntity();
        item.setType(type);
        item.setModel("Модель E2E");
        item.setSerialNumber(serial);
        item.setStatus(EquipmentStatus.AVAILABLE);
        equipment.saveAndFlush(item);
        record(EntityType.EQUIPMENT, item.getId(), Instant.now().minus(1, ChronoUnit.DAYS), author,
                new EquipmentHistorySnapshot().event(EquipmentHistoryEventApi.REGISTERED)
                        .equipment(equipmentMapper.toResponse(item)));
    }

    private void record(EntityType type, long id, Instant at, Account author, Object state) {
        history.saveAndFlush(EntityHistoryEntity.builder().entityType(type).entityId(id)
                .snapshot(mapper.writeValueAsStringOrThrow(state)).changedAt(at).changedByUserId(author.id()).build());
    }
}
