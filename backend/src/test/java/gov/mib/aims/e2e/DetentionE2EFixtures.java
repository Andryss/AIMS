package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.entity.DetentionRequestEntity;
import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.generated.model.DetentionRequestHistorySnapshot;
import gov.mib.aims.backend.model.DetentionRequestStatus;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.DetentionRequestRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.DetentionRequestMapper;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
import gov.mib.aims.e2e.E2EFixtures.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** Коммитит только предусловия: незавершённый инцидент и исходную заявку надзирателя. */
@RequiredArgsConstructor
@Transactional
public class DetentionE2EFixtures {
    private final IncidentRepository incidents;
    private final DetentionRequestRepository requests;
    private final EntityHistoryService history;
    private final IncidentSnapshotMapper incidentSnapshots;
    private final DetentionRequestMapper requestSnapshots;
    private final ChronoService clock;

    /** Данные субъекта и срока для заполнения формы. */
    public record DetentionInput(String name, String description, int days) { }

    /** Идентификатор и вид исходного инцидента. */
    public record PreparedIncident(long id, String location, long alienId, String alienName) { }

    /** Исходная новая заявка, созданная до начала UI-сценария UC18. */
    public record PreparedRequest(long id, PreparedIncident incident, DetentionInput input) { }

    /** Создаёт инцидент в работе у оперативного агента с видом из seed-справочника. */
    public PreparedIncident createActiveIncident(Account agent, AlienEntity alien) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        IncidentEntity incident = incidents.saveAndFlush(IncidentEntity.builder()
                .status(IncidentStatus.EXECUTING).eventType(IncidentEventType.CONTACT_SUSPECT)
                .location("Москва, вокзал E2E").description("Задержан субъект для передачи под стражу")
                .detectedAt(now).createdAt(now).updatedAt(now).createdByUserId(agent.id())
                .alienId(alien.getId()).responsibleUserId(agent.id()).executorUserIds(List.of(agent.id())).build());
        history.recordChange(EntityType.INCIDENT, incident.getId(), incidentSnapshots.toStorage(incident), agent.id());
        return new PreparedIncident(incident.getId(), incident.getLocation(), alien.getId(), alien.getName());
    }

    /** Готовит новую заявку и первую запись истории без выполнения тестируемой обработки. */
    public PreparedRequest createNewRequest(Account agent, PreparedIncident incident, DetentionInput input) {
        DetentionRequestEntity request = new DetentionRequestEntity();
        request.setIncidentId(incident.id());
        request.setAlienId(incident.alienId());
        request.setSubjectName(input.name());
        request.setSubjectDescription(input.description());
        request.setDurationDays(input.days());
        request.setStatus(DetentionRequestStatus.NEW);
        request.setCreatedByUserId(agent.id());
        request.setUpdatedAt(clock.now());
        requests.saveAndFlush(request);
        history.recordChange(EntityType.DETENTION_REQUEST, request.getId(),
                new DetentionRequestHistorySnapshot().request(requestSnapshots.toResponse(request)), agent.id());
        return new PreparedRequest(request.getId(), incident, input);
    }
}
