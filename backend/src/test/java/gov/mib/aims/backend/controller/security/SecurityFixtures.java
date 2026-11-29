package gov.mib.aims.backend.controller.security;

import gov.mib.aims.backend.services.file.FileStorage;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
import gov.mib.aims.backend.services.equipment.EquipmentService;
import gov.mib.aims.backend.services.equipment.EquipmentMovementService;
import gov.mib.aims.backend.services.tender.TenderService;
import gov.mib.aims.backend.services.detention.DetentionRequestService;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.Actor;

/** Данные коммитятся до HTTP-вызова; экземпляр фикстуры принадлежит одной итерации. */
final class SecurityFixtures {
    private final JdbcTemplate jdbc;
    private final FileStorage storage;
    private final ApplicationContext context;
    private Long fileId;
    private Long incidentId;
    private Long equipmentId;
    private Long tenderId;

    record Account(String login, String password) {
        @Override
        public String toString() { return login; }
    }

    private static final Map<Actor, Account> ACCOUNTS = Map.of(
            Actor.OPERATOR, new Account("operator", "operator"),
            Actor.ANALYST, new Account("analyst", "analyst"),
            Actor.ADMIN, new Account("admin", "admin"),
            Actor.AGENT, new Account("agent", "agent"),
            Actor.STOREKEEPER, new Account("storekeeper", "storekeeper"),
            Actor.TENDER_MANAGER, new Account("tender_manager", "admin"),
            Actor.MANAGEMENT, new Account("management", "admin"),
            Actor.PRISON_GUARD, new Account("prison_guard", "admin"),
            Actor.CLEANER, new Account("cleaner", "cleaner"));

    SecurityFixtures(JdbcTemplate jdbc, FileStorage storage, ApplicationContext context) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.context = context;
    }

    static Set<String> accountRoles() {
        return ACCOUNTS.keySet().stream().map(Enum::name).collect(java.util.stream.Collectors.toSet());
    }

    static Account account(Actor actor) {
        Account result = ACCOUNTS.get(actor);
        if (result == null) { throw new IllegalArgumentException("Нет учетной записи для " + actor); }
        return result;
    }

    long user(Actor actor) {
        var account = ACCOUNTS.getOrDefault(actor, ACCOUNTS.get(Actor.OPERATOR));
        return jdbc.queryForObject("select id from app_user where login=?", Long.class, account.login());
    }

    long alien() { return jdbc.queryForObject("select min(id) from alien", Long.class); }

    byte[] image() throws Exception {
        try (var input = getClass().getResourceAsStream("/e2e/incident-evidence.png")) {
            return java.util.Objects.requireNonNull(input, "Нет тестового PNG").readAllBytes();
        }
    }

    long file() throws Exception {
        if (fileId == null) {
            byte[] bytes = image();
            var descriptor = storage.store("security.png", "image/png", new ByteArrayInputStream(bytes), bytes.length);
            fileId = jdbc.queryForObject("insert into stored_file (storage_id,file_name,content_type,file_size,"
                    + "created_by_user_id) values (?,'security.png','image/png',?,?) returning id",
                    Long.class, descriptor.storageId(), bytes.length, user(Actor.OPERATOR));
        }
        return fileId;
    }

    long incident(String status) throws Exception {
        if (incidentId == null) {
            incidentId = jdbc.queryForObject("insert into incident (status,event_type,location,detected_at,description,"
                    + "created_by_user_id,alien_id,attachment_file_ids,responsible_user_id) "
                    + "values (?,'UNIDENTIFIED_SIGHTING','Security fixture',now(),'Security description',?,?,"
                    + "jsonb_build_array(?::bigint),?) returning id", Long.class,
                    status, user(Actor.OPERATOR), alien(), file(), user(Actor.AGENT));
            history(EntityType.INCIDENT, incidentId, Actor.OPERATOR);
        }
        return incidentId;
    }

    long incidentWithOtherResponsible(String status) throws Exception {
        long id = incident(status);
        jdbc.update("update incident set responsible_user_id=(select id from app_user where login='agent2') where id=?",
                id);
        return id;
    }

    Map<String, Object> incidentBody() throws Exception {
        return Map.of("eventType", "UNIDENTIFIED_SIGHTING", "location", "Security location",
                "detectedAt", "2026-01-01T10:00:00Z", "description", "Security description",
                "attachmentFileIds", List.of(file()));
    }

    Map<String, Object> incidentUpdate() {
        return Map.of("eventType", "UNIDENTIFIED_SIGHTING", "location", "Updated security location",
                "detectedAt", "2026-01-01T10:00:00Z", "description", "Updated security description",
                "additionalAttachmentFileIds", List.of());
    }

    long equipment() {
        if (equipmentId == null) {
            equipmentId = jdbc.queryForObject("insert into equipment_item (type,model,serial_number,status) "
                    + "values ('NEURALYZER','Security model','SEC-FIXTURE','AVAILABLE') returning id", Long.class);
            history(EntityType.EQUIPMENT, equipmentId, Actor.STOREKEEPER);
        }
        return equipmentId;
    }

    long tender(String status, Actor actor) {
        if (tenderId == null) {
            tenderId = jdbc.queryForObject("insert into tender (equipment_type,quantity,conditions,status,"
                    + "created_by_user_id) values ('NEURALYZER',1,'Security conditions',?,?) returning id",
                    Long.class, status, user(actor));
            history(EntityType.TENDER, tenderId, actor);
        }
        return tenderId;
    }

    long participant(String tenderStatus, String participantStatus, Actor actor) {
        return jdbc.queryForObject("insert into tender_participant (tender_id,name,proposal,status,created_by_user_id)"
                + " values (?,'Security supplier','Security proposal',?,?) returning id",
                Long.class, tender(tenderStatus, actor), participantStatus, user(actor));
    }

    Map<String, Object> tenderBody() {
        return Map.of("equipmentType", "NEURALYZER", "quantity", 1, "conditions", "Security conditions");
    }

    long movement(Actor actor) throws Exception {
        long id = jdbc.queryForObject("insert into equipment_movement (operation,status,incident_id,"
                + "responsible_user_id,created_by_user_id) values ('ISSUE','PENDING',?,?,?) returning id",
                Long.class, incident("PREPARATION_FOR_EXECUTION"), user(Actor.AGENT), user(actor));
        jdbc.update("insert into equipment_movement_item (movement_id,equipment_item_id) values (?,?)", id, equipment());
        history(EntityType.EQUIPMENT_MOVEMENT, id, actor);
        return id;
    }

    Map<String, Object> movementBody() throws Exception {
        return Map.of("operation", "ISSUE", "incidentId", incident("PREPARATION_FOR_EXECUTION"),
                "responsibleUserId", user(Actor.AGENT), "equipmentIds", List.of(equipment()));
    }

    long detention(Actor actor) throws Exception {
        long id = jdbc.queryForObject("insert into detention_request (incident_id,subject_name,subject_description,"
                + "duration_days,status,created_by_user_id,updated_at) "
                + "values (?,'Security subject','Security description',30,'NEW',?,now()) returning id",
                Long.class, incident("EXECUTING"), user(actor));
        history(EntityType.DETENTION_REQUEST, id, actor);
        return id;
    }

    Map<String, Object> detentionBody() throws Exception {
        return Map.of("incidentId", incident("EXECUTING"), "subjectName", "Security subject",
                "subjectDescription", "Security description", "durationDays", 30);
    }

    long cleanupReport() throws Exception {
        long incident = incident("EXECUTING");
        long report = jdbc.queryForObject("insert into cleanup_report (incident_id,description,created_by_user_id) "
                + "values (?,'Security cleanup',?) returning id", Long.class, incident, user(Actor.CLEANER));
        jdbc.update("update incident set cleanup_report_id=? where id=?", report, incident);
        return incident;
    }

    long notification(Actor actor) {
        return jdbc.queryForObject("insert into notification (recipient_user_id,message) "
                + "values (?,'Security notification') returning id", Long.class, user(actor));
    }

    long alert() {
        return jdbc.queryForObject("insert into monitoring_alert (external_event_id,source_system,status,"
                + "event_type,location,detected_at,description,raw_payload) values ('SEC-FIXTURE','Security','NEW',"
                + "'UNIDENTIFIED_SIGHTING','Security location',now(),'Security alert','{}') returning id", Long.class);
    }

    private void history(EntityType type, long id, Actor actor) {
        Object snapshot = switch (type) {
            case INCIDENT -> context.getBean(IncidentSnapshotMapper.class).toStorage(
                    context.getBean(IncidentRepository.class).findById(id).orElseThrow());
            case EQUIPMENT -> new EquipmentHistorySnapshot().event(EquipmentHistoryEventApi.REGISTERED)
                    .equipment(context.getBean(EquipmentService.class).getById(id));
            case EQUIPMENT_MOVEMENT -> new EquipmentMovementHistorySnapshot()
                    .movement(context.getBean(EquipmentMovementService.class).getById(id));
            case TENDER -> new TenderHistorySnapshot().tender(context.getBean(TenderService.class).getById(id))
                    .participants(List.of());
            case DETENTION_REQUEST -> new DetentionRequestHistorySnapshot()
                    .request(context.getBean(DetentionRequestService.class).getById(id));
            default -> throw new IllegalArgumentException("Нет снимка для " + type);
        };
        context.getBean(EntityHistoryService.class).recordChange(type, id, snapshot, user(actor));
    }
}
