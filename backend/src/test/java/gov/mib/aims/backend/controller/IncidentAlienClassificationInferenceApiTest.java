package gov.mib.aims.backend.controller;

import gov.mib.aims.backend.support.ApiTestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Реальное распознавание через API: модель, файловое хранилище и существующий HTTP-контракт.
 */
class IncidentAlienClassificationInferenceApiTest extends BaseApiTest {

    @Test
    void suggestsSpeciesFromRealImageWithoutChangingIncidentOrHistory() throws Exception {
        String operator = fixtures.signInAndGetToken("operator", "operator");
        long fileId = upload(operator, image(), "photo.png", MediaType.IMAGE_PNG_VALUE);
        long incidentId = readyIncident(operator, fileId);
        Long alienId = createSpecies();
        var before = jdbcTemplate.queryForMap("select * from incident where id=?", incidentId);
        Integer history = jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class);

        mockMvc.perform(post(url(incidentId)).header(HttpHeaders.AUTHORIZATION, analyst()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MATCH"))
                .andExpect(jsonPath("$.alien.id").value(alienId))
                .andExpect(jsonPath("$.confidence").value(closeTo(96.12965, 0.01)))
                .andExpect(jsonPath("$.alien.classificationKey").doesNotExist());

        assertThat(jdbcTemplate.queryForMap("select * from incident where id=?", incidentId)).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class)).isEqualTo(history);
    }

    @Test
    void rejectsCorruptImageAndAllowsTheNextPrediction() throws Exception {
        String operator = fixtures.signInAndGetToken("operator", "operator");
        long corrupt = upload(operator, "photo".getBytes(StandardCharsets.UTF_8),
                "broken.jpg", MediaType.IMAGE_JPEG_VALUE);
        long incidentId = readyIncident(operator, corrupt);
        createSpecies();
        String token = analyst();

        mockMvc.perform(post(url(incidentId)).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());

        long correct = upload(operator, image(), "photo.png", MediaType.IMAGE_PNG_VALUE);
        jdbcTemplate.update("update incident set attachment_file_ids=?::jsonb where id=?",
                "[" + correct + "]", incidentId);
        mockMvc.perform(post(url(incidentId)).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("MATCH"))
                .andExpect(jsonPath("$.confidence").value(closeTo(96.12965, 0.01)));
    }

    private long readyIncident(String token, long fileId) throws Exception {
        long incidentId = fixtures.createIncident(token, fileId);
        jdbcTemplate.update("update incident set status='READY_FOR_ANALYSIS' where id=?", incidentId);
        return incidentId;
    }

    private Long createSpecies() {
        return jdbcTemplate.queryForObject("insert into alien (name,description,threat_level,classification_key)"
                + " values ('Удильщик','Описание',3,'starfield_angler') returning id", Long.class);
    }

    private long upload(String token, byte[] bytes, String name, String contentType) throws Exception {
        var result = mockMvc.perform(multipart(ApiTestFixtures.FILES_URL)
                        .file(new MockMultipartFile("file", name, contentType, bytes))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private byte[] image() throws Exception {
        try (var stream = getClass().getResourceAsStream("/alien-classifier/source-01.png")) {
            return stream.readAllBytes();
        }
    }

    private String analyst() throws Exception {
        return "Bearer " + fixtures.signInAndGetToken("analyst", "analyst");
    }

    private String url(long id) {
        return "/api/v1/incidents/" + id + "/alien-classification";
    }

}
