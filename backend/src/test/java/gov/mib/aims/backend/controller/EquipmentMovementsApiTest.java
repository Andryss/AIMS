package gov.mib.aims.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Заявки на выдачу и возврат оборудования.
 */
class EquipmentMovementsApiTest extends BaseApiTest {

    private static final String URL = "/api/v1/equipment-movements";
    private String authorToken;
    private String warehouseToken;
    private long incidentId;
    private long holderId;
    private long equipmentId;

    @BeforeEach
    void prepareWarehouseAndIncident() throws Exception {
        authorToken = fixtures.signInAndGetToken("operator", "operator");
        warehouseToken = fixtures.signInAndGetToken("storekeeper", "storekeeper");
        incidentId = fixtures.createIncident(authorToken, fixtures.uploadFile(authorToken));
        holderId = appUserRepository.findByLogin("agent").orElseThrow().getId();
        equipmentId = register("SN-001");
    }

    @Test
    void createIssueLeavesEquipmentOnShelfAndRecordsHistory() throws Exception {
        long id = createIssue(5);
        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.responsibleUserId").doesNotExist())
                .andExpect(jsonPath("$.incidentId").value(incidentId))
                .andExpect(jsonPath("$.equipmentType").value("NEURALYZER"))
                .andExpect(jsonPath("$.quantity").value(5))
                .andExpect(jsonPath("$.equipment", hasSize(0)))
                .andExpect(jsonPath("$.completedAt").doesNotExist());
        assertThat(jdbcTemplate.queryForObject("select status from equipment_item where id = ?",
                String.class, equipmentId)).isEqualTo("AVAILABLE");
        mockMvc.perform(get(URL + "/" + id + "/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].snapshot.movement.status").value("PENDING"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"operator", "storekeeper", "admin"})
    void pendingRequestCanBeEditedByAuthorOrStorekeeper(String login) throws Exception {
        long id = createIssue(1);
        String token = fixtures.signInAndGetToken(login, login);
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(demand(2).replace("NEURALYZER", "NEUTRALIZER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.equipmentType").value("NEUTRALIZER"));
        mockMvc.perform(get(URL + "/" + id + "/history").param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].snapshot.movement.quantity").value(1));
    }

    @Test
    void unrelatedAuthorCannotEditAndIncidentCannotBeChanged() throws Exception {
        long id = createIssue(1);
        String agent = fixtures.signInAndGetToken("agent", "agent");
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + agent)
                        .contentType(APPLICATION_JSON).content(demand(1)))
                .andExpect(status().isForbidden());
        long otherIncident = fixtures.createIncident(authorToken, fixtures.uploadFile(authorToken));
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(demand(1)
                                .replace("\"incidentId\":" + incidentId, "\"incidentId\":" + otherIncident)))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "duplicate", "zero", "negative", "quantity", "items", "type", "source",
            "operation", "incident"})
    void invalidRequestIsRejectedWithoutCreatingHistory(String invalid) throws Exception {
        String request = switch (invalid) {
            case "empty" -> body("ISSUE", null, List.of());
            case "duplicate" -> body("ISSUE", null, List.of(equipmentId, equipmentId));
            case "zero" -> demand(0);
            case "negative" -> demand(-1);
            case "quantity" -> objectMapper.writeValueAsString(Map.of("operation", "ISSUE",
                    "incidentId", incidentId, "equipmentType", "NEURALYZER"));
            case "items" -> demand(1).replace("}", ",\"equipmentIds\":[1]}");
            case "type" -> demand(1).replace("equipmentType", "noType");
            case "source" -> body("RETURN", null, List.of(equipmentId));
            case "operation" -> body("UNKNOWN", null, List.of(equipmentId));
            case "incident" -> demand(1)
                    .replace("\"incidentId\":" + incidentId, "\"incidentId\":999999");
            default -> throw new IllegalArgumentException(invalid);
        };
        int expected = "incident".equals(invalid) ? 404 : 400;
        mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(request)).andExpect(status().is(expected));
        assertThat(jdbcTemplate.queryForObject("select count(*) from equipment_movement", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from entity_history where entity_type = ?",
                Integer.class, "EQUIPMENT_MOVEMENT")).isZero();
    }

    @Test
    void issueRequiresRecipientOnlyAtHandover() throws Exception {
        long id = createIssue(1);
        change(id, "PROCESSING", warehouseToken, 200);
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"COMPLETED\",\"recipientUserId\":999999}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(
                                Map.of("status", "COMPLETED", "recipientUserId", holderId, "equipmentIds", List.of(equipmentId)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.equipment[0].holderUserId").value(holderId));
    }

    @Test
    void movementListFiltersAndPages() throws Exception {
        long id = createIssue(1);
        mockMvc.perform(get(URL).param("incidentId", Long.toString(incidentId)).param("status", "PENDING")
                        .param("operation", "ISSUE").header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20));
        mockMvc.perform(get(URL).param("equipmentId", Long.toString(equipmentId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
        complete(id);
        long returned = createReturn(id, equipmentId);
        completeReturn(returned);
        createIssue(2);
        mockMvc.perform(get(URL).param("equipmentId", Long.toString(equipmentId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].id").value(returned)).andExpect(jsonPath("$.items[1].id").value(id));
    }

    @Test
    void paginationCountsOnlyMatchingMovements() throws Exception {
        createIssue(1);
        long newest = createIssue(2);
        change(createIssue(1), "CANCELLED", warehouseToken, 200);
        mockMvc.perform(get(URL).param("size", "1")
                        .param("status", "PENDING").param("incidentId", Long.toString(incidentId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items[0].id").value(newest));
        mockMvc.perform(get(URL).param("status", "PENDING").param("size", "1").param("page", "3")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void movementHistoryPreservesEarlierItemDetails() throws Exception {
        long id = createIssue(1);
        complete(id);
        completeReturn(createReturn(id, equipmentId));
        mockMvc.perform(put("/api/v1/equipment/" + equipmentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content("""
                                {"type":"NEURALYZER","model":"Renamed","serialNumber":"SN-RENAMED"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get(URL + "/" + id + "/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[2].snapshot.movement.equipment[0].serialNumber").value("SN-001"));
    }

    @Test
    void issueAndPartialReturnsUpdateHoldersAndHistory() throws Exception {
        long second = register("SN-002");
        long issue = createIssue(2);
        complete(issue, equipmentId, second);
        assertThat(jdbcTemplate.queryForObject("select holder_user_id from equipment_item where id = ?",
                Long.class, equipmentId)).isEqualTo(holderId);
        long firstReturn = createReturn(issue, equipmentId);
        mockMvc.perform(get(URL + "/" + firstReturn).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.equipmentType").value("NEURALYZER"))
                .andExpect(jsonPath("$.quantity").value(1));
        completeReturn(firstReturn);
        mockMvc.perform(get("/api/v1/equipment").param("holderUserId", Long.toString(holderId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(second));
        completeReturn(createReturn(issue, second));
        assertThat(jdbcTemplate.queryForObject("select count(*) from equipment_item where status = 'ISSUED'",
                Integer.class)).isZero();
        mockMvc.perform(get("/api/v1/equipment/" + equipmentId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[1].snapshot.event").value("ISSUED"))
                .andExpect(jsonPath("$.items[1].snapshot.movementId").value(issue))
                .andExpect(jsonPath("$.items[2].snapshot.event").value("RETURNED"))
                .andExpect(jsonPath("$.items[2].snapshot.movementId").value(firstReturn));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "REJECTED"})
    void cancellationAndRejectionRequireReasonAndDoNotMoveEquipment(String target) throws Exception {
        long id = createIssue(1);
        mockMvc.perform(patch(URL + "/" + id + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"" + target + "\",\"comment\":\"  \"}"))
                .andExpect(status().isBadRequest());
        change(id, target, warehouseToken, 200);
        assertThat(jdbcTemplate.queryForObject("select status from equipment_item where id = ?",
                String.class, equipmentId)).isEqualTo("AVAILABLE");
        mockMvc.perform(get(URL + "/" + id + "/history").param("page", "1").param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].snapshot.transitionComment").value("Причина"));
    }

    @ParameterizedTest
    @CsvSource({
            "PENDING,PROCESSING,200", "PENDING,COMPLETED,400", "PENDING,PENDING,400",
            "PENDING,CANCELLED,200", "PENDING,REJECTED,200", "PROCESSING,COMPLETED,200",
            "PROCESSING,CANCELLED,200", "PROCESSING,REJECTED,200", "PROCESSING,PENDING,400",
            "PROCESSING,PROCESSING,400", "COMPLETED,COMPLETED,400", "COMPLETED,CANCELLED,400",
            "CANCELLED,PROCESSING,400", "REJECTED,PROCESSING,400"
    })
    void statusTransitionsFollowLifecycle(String from, String target, int expected) throws Exception {
        long id = createIssue(1);
        if (from.equals("PROCESSING") || from.equals("COMPLETED")) {
            change(id, "PROCESSING", warehouseToken, 200);
        }
        if (!from.equals("PENDING") && !from.equals("PROCESSING")) {
            change(id, from, warehouseToken, 200);
        }
        int before = jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class);
        change(id, target, warehouseToken, expected);
        if (expected == 400) {
            assertThat(jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class))
                    .isEqualTo(before);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"operator", "analyst", "agent", "cleaner"})
    void onlyWarehouseCanProcessMovement(String login) throws Exception {
        long id = createIssue(1);
        change(id, "PROCESSING", fixtures.signInAndGetToken(login, login), 403);
    }

    @Test
    void authorCanCancelButAnotherEmployeeCannot() throws Exception {
        long id = createIssue(1);
        change(id, "CANCELLED", fixtures.signInAndGetToken("agent", "agent"), 403);
        change(id, "CANCELLED", authorToken, 200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"storekeeper", "admin"})
    void warehouseCanRemoveUnavailableItemDuringProcessingAndIssueTheRest(String login) throws Exception {
        long other = register("SN-002");
        long id = createIssue(2);
        change(id, "PROCESSING", warehouseToken, 200);
        long competing = createIssue(1);
        complete(competing, other);
        handover(id, 409, equipmentId, other);

        String token = fixtures.signInAndGetToken(login, login);
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(demand(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.quantity").value(1)).andExpect(jsonPath("$.equipment", hasSize(0)));
        mockMvc.perform(get(URL + "/" + id + "/history").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[1].snapshot.movement.quantity").value(2))
                .andExpect(jsonPath("$.items[2].snapshot.movement.quantity").value(1));

        change(id, "COMPLETED", warehouseToken, 200);
        assertThat(jdbcTemplate.queryForObject("select current_issue_movement_id from equipment_item where id = ?",
                Long.class, equipmentId)).isEqualTo(id);
        assertThat(jdbcTemplate.queryForObject("select current_issue_movement_id from equipment_item where id = ?",
                Long.class, other)).isEqualTo(competing);
    }

    @Test
    void processingIssueCanUseNewStockInsteadOfAnUnavailableItem() throws Exception {
        long id = createIssue(1);
        change(id, "PROCESSING", warehouseToken, 200);
        complete(createIssue(1));
        long replacement = register("SN-NEW");
        handover(id, 409, equipmentId);
        handover(id, 200, replacement);
        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.equipment", hasSize(1)))
                .andExpect(jsonPath("$.equipment[0].id").value(replacement))
                .andExpect(jsonPath("$.equipment[0].status").value("ISSUED"));
    }

    @Test
    void authorCannotModifyRequestTakenByWarehouse() throws Exception {
        long id = createIssue(1);
        change(id, "PROCESSING", warehouseToken, 200);
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(demand(1)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMPLETED", "CANCELLED", "REJECTED"})
    void terminalRequestsCannotBeEdited(String target) throws Exception {
        long id = createIssue(1);
        change(id, "PROCESSING", warehouseToken, 200);
        change(id, target, warehouseToken, 200);
        mockMvc.perform(put(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content(demand(1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void oneInvalidItemRollsBackWholeMovement() throws Exception {
        long second = register("SN-002");
        long combined = createIssue(2);
        long competing = createIssue(1);
        complete(competing, second);
        change(combined, "PROCESSING", warehouseToken, 200);
        int before = jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class);
        handover(combined, 409, equipmentId, second);
        assertThat(jdbcTemplate.queryForObject("select status from equipment_movement where id = ?",
                String.class, combined)).isEqualTo("PROCESSING");
        assertThat(jdbcTemplate.queryForObject("select status from equipment_item where id = ?",
                String.class, equipmentId)).isEqualTo("AVAILABLE");
        assertThat(jdbcTemplate.queryForObject("select count(*) from entity_history", Integer.class)).isEqualTo(before);
    }

    @Test
    void returnCannotCloseAnOlderIssueAfterReissue() throws Exception {
        long issue = createIssue(1);
        complete(issue);
        long staleReturn = createReturn(issue, equipmentId);
        completeReturn(createReturn(issue, equipmentId));
        long nextIssue = createIssue(1);
        complete(nextIssue);
        change(staleReturn, "PROCESSING", warehouseToken, 200);
        finishReturn(staleReturn, 409);
        assertThat(jdbcTemplate.queryForObject("select current_issue_movement_id from equipment_item where id = ?",
                Long.class, equipmentId)).isEqualTo(nextIssue);
        mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(body("RETURN", issue, List.of(equipmentId))))
                .andExpect(status().isConflict());
    }

    @Test
    void returnMustMatchCompletedIssueAndHolder() throws Exception {
        long issue = createIssue(1);
        mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(body("RETURN", issue, List.of(equipmentId))))
                .andExpect(status().isBadRequest());
        complete(issue);
        long returned = createReturn(issue, equipmentId);
        mockMvc.perform(get(URL + "/" + returned).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responsibleUserId").value(holderId));
        change(returned, "PROCESSING", warehouseToken, 200);
        change(returned, "COMPLETED", warehouseToken, 400);
        finishReturn(returned, 200);
    }

    @Test
    void linkingATenderRequiresAccessToTheSourceMovement() throws Exception {
        long issue = createIssue(2);
        change(issue, "PROCESSING", warehouseToken, 200);
        String manager = fixtures.signInAndGetToken("tender_manager", "admin");
        mockMvc.perform(post("/api/v1/tenders").header(HttpHeaders.AUTHORIZATION, "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of(
                                "incidentId", incidentId, "equipmentType", "NEURALYZER", "quantity", 1,
                                "equipmentMovementId", issue))))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenderTracksItsSourceRequestAndCannotBeReassigned() throws Exception {
        long issue = createIssue(5);
        change(issue, "PROCESSING", warehouseToken, 200);
        String url = "/api/v1/tenders";
        String auth = "Bearer " + warehouseToken;
        String body = objectMapper.writeValueAsString(Map.of("incidentId", incidentId,
                "equipmentType", "NEURALYZER", "quantity", 4, "equipmentMovementId", issue));
        mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, auth).contentType(APPLICATION_JSON)
                        .content(body.replace("NEURALYZER", "NEUTRALIZER"))).andExpect(status().isBadRequest());
        long tender = id(mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.equipmentMovementId").value(issue)).andReturn());
        mockMvc.perform(get(url).param("equipmentMovementId", Long.toString(issue))
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(tender));
        mockMvc.perform(get(url).param("equipmentMovementId", Long.toString(createIssue(1)))
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
        mockMvc.perform(put(url + "/" + tender).header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of(
                                "incidentId", incidentId, "equipmentType", "NEURALYZER", "quantity", 4))))
                .andExpect(status().isBadRequest());
    }

    private void completeReturn(long id) throws Exception {
        change(id, "PROCESSING", warehouseToken, 200);
        finishReturn(id, 200);
    }

    private void finishReturn(long id, int expected) throws Exception {
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().is(expected));
    }

    private void change(long id, String target, String token, int expected) throws Exception {
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(
                                "COMPLETED".equals(target) ? Map.of("status", target, "recipientUserId", holderId,
                                        "equipmentIds", List.of(equipmentId))
                                        : Map.of("status", target, "comment", "  Причина  "))))
                .andExpect(status().is(expected));
    }

    @Test
    void handoverRequiresExactlyTheRequestedNumberOfDistinctMatchingItems() throws Exception {
        long id = createIssue(2);
        long other = register("SN-OTHER");
        jdbcTemplate.update("update equipment_item set type = 'NEUTRALIZER' where id = ?", other);
        change(id, "PROCESSING", warehouseToken, 200);
        handover(id, 400);
        handover(id, 400, equipmentId);
        handover(id, 400, equipmentId, equipmentId);
        handover(id, 400, equipmentId, other);
        handover(id, 404, equipmentId, 999999L);
        assertThat(jdbcTemplate.queryForObject("select count(*) from equipment_movement_item", Integer.class)).isZero();
        handover(id, 200, equipmentId, register("SN-NEW"));
    }

    private void handover(long id, int expected, long... ids) throws Exception {
        mockMvc.perform(patch(URL + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(
                                Map.of("status", "COMPLETED", "recipientUserId", holderId, "equipmentIds", ids))))
                .andExpect(status().is(expected));
    }

    private void complete(long id, long... ids) throws Exception {
        change(id, "PROCESSING", warehouseToken, 200);
        handover(id, 200, ids.length == 0 ? new long[]{equipmentId} : ids);
        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completedAt").isNotEmpty());
    }

    private long createReturn(long issueId, long itemId) throws Exception {
        return id(mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON).content(body("RETURN", issueId, List.of(itemId))))
                .andExpect(status().isCreated()).andReturn());
    }

    private long register(String serial) throws Exception {
        return id(mockMvc.perform(post("/api/v1/equipment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + warehouseToken)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of(
                                "type", "NEURALYZER", "model", "Model A", "serialNumber", serial))))
                .andExpect(status().isCreated()).andReturn());
    }

    private long createIssue(int quantity) throws Exception {
        return id(mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken)
                        .contentType(APPLICATION_JSON)
                        .content(demand(quantity)))
                .andExpect(status().isCreated()).andReturn());
    }

    private String demand(int quantity) {
        return objectMapper.writeValueAsString(Map.of("operation", "ISSUE", "incidentId", incidentId,
                "equipmentType", "NEURALYZER", "quantity", quantity));
    }

    private String body(String operation, Long sourceId, List<Long> items) {
        return "{\"operation\":\"" + operation + "\",\"incidentId\":" + incidentId
                + ",\"sourceIssueMovementId\":" + sourceId
                + ",\"equipmentIds\":" + objectMapper.writeValueAsString(items) + "}";
    }

    private long id(MvcResult result) throws Exception {
        return json(result).get("id").asLong();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
