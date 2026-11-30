package gov.mib.aims.backend.controller.security.data;

import gov.mib.aims.backend.model.FileDescriptor;
import gov.mib.aims.backend.services.file.FileStorage;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import io.qameta.allure.Allure;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.util.Map;
import java.util.Objects;

/** Каждый create-метод создаёт новые данные; скрытого кеширования и выбора владельца нет. */
public class SecurityTestData {
    public enum NoData {
        INSTANCE
    }
    public record StoredFile(long id) {
    }
    public record Incident(long id) {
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
        return Allure.step("Создать инцидент DRAFT от имени OPERATOR", () -> {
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
                        'DRAFT', 'UNIDENTIFIED_SIGHTING', 'Security fixture', now(), 'Security description',
                        ?, ?, jsonb_build_array(?::bigint), ?
                    )
                    RETURNING id
                    """, Long.class,
                    findUserId("operator"), alienId, attachment.id(), findUserId("agent"));
            AllureTestDataWriter.snapshot("Созданный инцидент", Map.of("id", id, "status", "DRAFT",
                    "creator", "OPERATOR", "responsible", "AGENT", "attachmentId", attachment.id()));
            return new Incident(id);
        });
    }

    private long findUserId(String login) {
        return jdbc.queryForObject("""
                SELECT id
                FROM app_user
                WHERE login = ?
                """, Long.class, login);
    }
}
