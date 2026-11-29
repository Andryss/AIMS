package gov.mib.aims.backend.controller.security;

import gov.mib.aims.backend.BaseDbTest;
import gov.mib.aims.backend.config.StorageProperties;
import gov.mib.aims.backend.services.file.FileStorage;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** История в положительных HTTP-сценариях должна содержать реальные снимки. */
@SpringBootTest(properties = "spring.autoconfigure.exclude="
        + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration")
class SecurityFixturesTest extends BaseDbTest {
    @Autowired private FileStorage storage;
    @Autowired private StorageProperties properties;
    @Autowired private org.springframework.context.ApplicationContext context;

    @ParameterizedTest
    @ValueSource(strings = {"INCIDENT", "EQUIPMENT", "EQUIPMENT_MOVEMENT", "TENDER", "DETENTION_REQUEST"})
    void historyFixtureHasAValidSnapshot(String type, @TempDir Path directory) throws Exception {
        properties.setBasePath(directory.toString());
        var fixtures = new SecurityFixtures(jdbcTemplate, storage, context);
        long id = switch (type) {
            case "INCIDENT" -> fixtures.incident("DRAFT");
            case "EQUIPMENT" -> fixtures.equipment();
            case "EQUIPMENT_MOVEMENT" -> fixtures.movement(SecurityAccessCases.Actor.ADMIN);
            case "TENDER" -> fixtures.tender("NEED", SecurityAccessCases.Actor.ADMIN);
            case "DETENTION_REQUEST" -> fixtures.detention(SecurityAccessCases.Actor.ADMIN);
            default -> throw new IllegalArgumentException(type);
        };
        assertThat(jdbcTemplate.queryForObject("select count(*) from entity_history where entity_type=? "
                + "and entity_id=? and snapshot is not null", Integer.class, type, id)).isGreaterThan(0);
    }
}
