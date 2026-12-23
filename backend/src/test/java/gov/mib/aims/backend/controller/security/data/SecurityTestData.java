package gov.mib.aims.backend.controller.security.data;

import gov.mib.aims.backend.config.TestChronoConfig;
import gov.mib.aims.backend.model.FileDescriptor;
import gov.mib.aims.backend.services.file.FileStorage;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import io.qameta.allure.Allure;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;

/** Каждый create-метод создаёт новые данные; скрытого кеширования и выбора владельца нет. */
public class SecurityTestData {
    public enum NoData {
        INSTANCE
    }
    public record StoredFile(long id) {
    }
    public record Incident(long id, long alienId, long agentId, long attachmentId) {
    }
    public record AnalyticsPeriod(OffsetDateTime from, OffsetDateTime to) {
    }
    public record Alien(long id) {
    }
    public record Equipment(long id) {
    }
    public record Movement(long id, long incidentId) {
    }
    public record Tender(long id, long participantId) {
    }
    public record Detention(long id, long incidentId) {
    }
    public record Notification(long id) {
    }
    public record MonitoringAlert(long id) {
    }

    private final JdbcTemplate jdbc;
    private final FileStorage storage;

    public SecurityTestData(JdbcTemplate jdbc, FileStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    public NoData noDataRequired() {
        return Allure.step("Дополнительные данные не нужны", () -> NoData.INSTANCE);
    }

    public AnalyticsPeriod analyticsPeriod() {
        return Allure.step("Выбрать последние 30 дней до фиксированного тестового времени", () ->
                new AnalyticsPeriod(
                        TestChronoConfig.FIXED_INSTANT.minus(30, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC),
                        TestChronoConfig.FIXED_INSTANT.atOffset(ZoneOffset.UTC)));
    }

    public Resource loadUploadFile() throws Exception {
        return Allure.step("Загрузить тестовый PNG security.png", () -> {
            try (InputStream input = getClass().getResourceAsStream("/e2e/incident-evidence.png")) {
                byte[] bytes = Objects.requireNonNull(input, "Нет тестового PNG").readAllBytes();
                return new ByteArrayResource(bytes) {
                    @Override
                    public String getFilename() {
                        return "security.png";
                    }
                };
            }
        });
    }

    public StoredFile createStoredFile() throws Exception {
        return Allure.step("Сохранить PNG и создать запись о файле", () -> {
            Resource file = loadUploadFile();
            try (InputStream input = file.getInputStream()) {
                FileDescriptor descriptor = storage.store(file.getFilename(), "image/png", input, file.contentLength());
                long id = jdbc.queryForObject("""
                        INSERT INTO stored_file (
                            storage_id, file_name, content_type, file_size, created_by_user_id
                        )
                        VALUES (?, 'security.png', 'image/png', ?, ?)
                        RETURNING id
                        """, Long.class,
                        descriptor.storageId(), file.contentLength(), findUserId("operator"));
                AllureTestDataWriter.snapshot("Созданный файл", Map.of("id", id, "name", "security.png"));
                return new StoredFile(id);
            }
        });
    }

    public Incident createDraftIncident() throws Exception {
        return createIncident("DRAFT");
    }

    public Incident createAnalysisIncident() throws Exception {
        return createIncident("READY_FOR_ANALYSIS");
    }

    public Incident createAssignableIncident() throws Exception {
        return createIncident("READY_FOR_EXECUTION");
    }

    public Incident createExecutingIncident() throws Exception {
        return createIncident("EXECUTING");
    }

    private Incident createIncident(String status) throws Exception {
        return Allure.step("Создать инцидент " + status + " от имени OPERATOR", () -> {
            StoredFile attachment = createStoredFile();
            long alienId = jdbc.queryForObject("""
                    SELECT min(id)
                    FROM alien
                    """, Long.class);
            long id = jdbc.queryForObject("""
                    INSERT INTO incident (
                        status, event_type, location, detected_at, description,
                        created_by_user_id, alien_id, attachment_file_ids, responsible_user_id
                    )
                    VALUES (
                        ?, 'UNIDENTIFIED_SIGHTING', 'Security fixture', now(), 'Security description',
                        ?, ?, jsonb_build_array(?::bigint), ?
                    )
                    RETURNING id
                    """, Long.class,
                    status, findUserId("operator"), alienId, attachment.id(), findUserId("agent"));
            AllureTestDataWriter.snapshot("Созданный инцидент", Map.of("id", id, "status", status,
                    "creator", "OPERATOR", "responsible", "AGENT", "attachmentId", attachment.id()));
            return new Incident(id, alienId, findUserId("agent"), attachment.id());
        });
    }

    public Incident createIncidentWithCleanupReport() throws Exception {
        return Allure.step("Создать выполняемый инцидент с отчётом об очистке", () -> {
            Incident incident = createExecutingIncident();
            long reportId = jdbc.queryForObject("""
                    INSERT INTO cleanup_report (incident_id, description, created_by_user_id)
                    VALUES (?, 'Security cleanup report', ?)
                    RETURNING id
                    """, Long.class, incident.id(), findUserId("cleaner"));
            jdbc.update("""
                    UPDATE incident SET cleanup_report_id = ?, cleanup_status = 'EXECUTION' WHERE id = ?
                    """, reportId, incident.id());
            return incident;
        });
    }

    public Alien createAlien() {
        return Allure.step("Создать запись в базе знаний об инопланетянах", () -> {
            long id = jdbc.queryForObject("""
                    INSERT INTO alien (name, description, threat_level)
                    VALUES ('Security alien', 'Security description', 2)
                    RETURNING id
                    """, Long.class);
            return new Alien(id);
        });
    }

    public Equipment createEquipment() {
        return Allure.step("Создать доступное оборудование на складе", () -> {
            long id = jdbc.queryForObject("""
                    INSERT INTO equipment_item (type, model, serial_number, status)
                    VALUES ('NEURALYZER', 'Security model', 'SECURITY-EXISTING', 'AVAILABLE')
                    RETURNING id
                    """, Long.class);
            return new Equipment(id);
        });
    }

    public Movement createPendingMovementByOperator() throws Exception {
        return createPendingMovement("operator");
    }

    public Movement createPendingMovementByAnalyst() throws Exception {
        return createPendingMovement("analyst");
    }

    public Movement createPendingMovementByAgent() throws Exception {
        return createPendingMovement("agent");
    }

    private Movement createPendingMovement(String creator) throws Exception {
        return Allure.step("Создать заявку на выдачу PENDING: автор " + creator, () -> {
            Incident incident = createExecutingIncident();
            long id = jdbc.queryForObject("""
                    INSERT INTO equipment_movement (
                        operation, status, incident_id, equipment_type, quantity, created_by_user_id
                    )
                    VALUES ('ISSUE', 'PENDING', ?, 'NEURALYZER', 1, ?)
                    RETURNING id
                    """, Long.class, incident.id(), findUserId(creator));
            return new Movement(id, incident.id());
        });
    }

    public Tender createTenderNeedByStorekeeper() {
        return createTender("NEED", false);
    }

    public Tender createTenderCollectingOffers() {
        return createTender("COLLECTING_OFFERS", false);
    }

    public Tender createTenderWithParticipant() {
        return createTender("COLLECTING_OFFERS", true);
    }

    public Tender createTenderAwaitingDelivery() {
        return createTender("AWAITING_DELIVERY", true);
    }

    private Tender createTender(String status, boolean participantRequired) {
        return Allure.step("Создать тендер " + status + " от имени STOREKEEPER", () -> {
            long id = jdbc.queryForObject("""
                    INSERT INTO tender (equipment_type, quantity, conditions, status, created_by_user_id)
                    VALUES ('NEURALYZER', 1, 'Security conditions', ?, ?)
                    RETURNING id
                    """, Long.class, status, findUserId("storekeeper"));
            long participantId = 0;
            if (participantRequired) {
                participantId = jdbc.queryForObject("""
                        INSERT INTO tender_participant (tender_id, name, proposal, status, created_by_user_id)
                        VALUES (?, 'Security supplier', 'Security proposal', ?, ?)
                        RETURNING id
                        """, Long.class, id, status.equals("AWAITING_DELIVERY") ? "WINNER" : "PARTICIPATING",
                        findUserId("tender_manager"));
            }
            return new Tender(id, participantId);
        });
    }

    public Detention createNewDetentionByAgent() throws Exception {
        return Allure.step("Создать заявку на заключение NEW от имени AGENT", () -> {
            Incident incident = createExecutingIncident();
            long id = jdbc.queryForObject("""
                    INSERT INTO detention_request (
                        incident_id, subject_name, subject_description, duration_days,
                        status, created_by_user_id, updated_at
                    )
                    VALUES (?, 'Security subject', 'Security description', 7, 'NEW', ?, now())
                    RETURNING id
                    """, Long.class, incident.id(), findUserId("agent"));
            return new Detention(id, incident.id());
        });
    }

    public Notification createNotificationForOperator() {
        return createNotification("operator");
    }

    public Notification createNotificationForAnalyst() {
        return createNotification("analyst");
    }

    public Notification createNotificationForAdmin() {
        return createNotification("admin");
    }

    public Notification createNotificationForAgent() {
        return createNotification("agent");
    }

    public Notification createNotificationForCleaner() {
        return createNotification("cleaner");
    }

    public Notification createNotificationForStorekeeper() {
        return createNotification("storekeeper");
    }

    public Notification createNotificationForTenderManager() {
        return createNotification("tender_manager");
    }

    public Notification createNotificationForManagement() {
        return createNotification("management");
    }

    public Notification createNotificationForPrisonGuard() {
        return createNotification("prison_guard");
    }

    private Notification createNotification(String recipient) {
        return Allure.step("Создать непрочитанное уведомление: получатель " + recipient, () -> {
            long id = jdbc.queryForObject("""
                    INSERT INTO notification (recipient_user_id, message)
                    VALUES (?, 'Security notification')
                    RETURNING id
                    """, Long.class, findUserId(recipient));
            return new Notification(id);
        });
    }

    public MonitoringAlert createMonitoringAlert() {
        return Allure.step("Создать необработанный алерт внешнего мониторинга", () -> {
            long id = jdbc.queryForObject("""
                    INSERT INTO monitoring_alert (
                        external_event_id, source_system, status, event_type, location,
                        detected_at, description, raw_payload
                    )
                    VALUES ('security-existing', 'Security source', 'NEW', 'UNIDENTIFIED_SIGHTING',
                            'Security location', now(), 'Security alert', '{}')
                    RETURNING id
                    """, Long.class);
            return new MonitoringAlert(id);
        });
    }

    public Long findOperatorId() {
        return Allure.step("Найти учётную запись OPERATOR", () -> findUserId("operator"));
    }

    private long findUserId(String login) {
        return jdbc.queryForObject("""
                SELECT id
                FROM app_user
                WHERE login = ?
                """, Long.class, login);
    }
}
