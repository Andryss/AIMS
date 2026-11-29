package gov.mib.aims.backend.controller.security;

import gov.mib.aims.backend.model.Role;
import org.springframework.web.bind.annotation.RequestMethod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static gov.mib.aims.backend.controller.security.SecurityAccessCases.Actor.*;
import static org.springframework.web.bind.annotation.RequestMethod.*;

/** Явный контракт запросов и доступа; ожидания не читаются из проверяемого приложения. */
final class SecurityAccessCases {

    private SecurityAccessCases() { }

    enum Actor {
        OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER,
        ANONYMOUS, VALID_API_KEY, INVALID_API_KEY
    }

    record Operation(RequestMethod method, String path) implements Comparable<Operation> {
        @Override
        public String toString() {
            return method + " " + path;
        }

        @Override
        public int compareTo(Operation other) {
            return toString().compareTo(other.toString());
        }
    }

    record PreparedRequest(String path, Object body, boolean multipart, Map<String, String> headers) {
        PreparedRequest(String path, Object body) {
            this(path, body, false, Map.of());
        }
    }

    @FunctionalInterface
    interface Preparation {
        PreparedRequest prepare(SecurityFixtures fixtures, Actor actor) throws Exception;
    }

    record AccessCase(String id, Operation operation, Preparation prepare, Map<Actor, Integer> expected) { }

    static List<AccessCase> cases() {
        // Эти группы — явные ожидания теста, а не вычисление из Role.getPermissions().
        var all = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER,
                MANAGEMENT, PRISON_GUARD, CLEANER), actors());
        var incidentWrite = matrix(actors(OPERATOR, ADMIN),
                actors(ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var analysts = matrix(actors(ANALYST, ADMIN),
                actors(OPERATOR, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var assign = matrix(actors(ADMIN, AGENT),
                actors(OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var status = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT),
                actors(STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var comment = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, CLEANER),
                actors(STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD));
        var alienRead = matrix(actors(ANALYST, ADMIN, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER),
                actors(OPERATOR, STOREKEEPER, TENDER_MANAGER));
        var equipmentRead = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER,
                TENDER_MANAGER, MANAGEMENT), actors(PRISON_GUARD, CLEANER));
        var equipmentWrite = matrix(actors(ADMIN, STOREKEEPER),
                actors(OPERATOR, ANALYST, AGENT, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var movementRead = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, MANAGEMENT),
                actors(TENDER_MANAGER, PRISON_GUARD, CLEANER));
        var movementWrite = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER),
                actors(TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var tenderRead = matrix(actors(ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT),
                actors(OPERATOR, ANALYST, AGENT, PRISON_GUARD, CLEANER));
        var tenderWrite = matrix(actors(ADMIN, STOREKEEPER, TENDER_MANAGER),
                actors(OPERATOR, ANALYST, AGENT, MANAGEMENT, PRISON_GUARD, CLEANER));
        var tenderManage = matrix(actors(ADMIN, TENDER_MANAGER),
                actors(OPERATOR, ANALYST, AGENT, STOREKEEPER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var detentionRead = matrix(actors(ADMIN, AGENT, MANAGEMENT, PRISON_GUARD),
                actors(OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, CLEANER));
        var detentionCreate = matrix(actors(ADMIN, AGENT),
                actors(OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        var detentionEdit = matrix(actors(ADMIN, AGENT, PRISON_GUARD),
                actors(OPERATOR, ANALYST, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER));
        var cleaner = matrix(actors(CLEANER),
                actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD));
        var fileRead = matrix(actors(OPERATOR, ANALYST, ADMIN, AGENT, MANAGEMENT, CLEANER),
                actors(STOREKEEPER, TENDER_MANAGER, PRISON_GUARD));
        var analytics = matrix(actors(ADMIN, MANAGEMENT),
                actors(OPERATOR, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, PRISON_GUARD, CLEANER));
        var monitoring = matrix(actors(OPERATOR),
                actors(ANALYST, ADMIN, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        List<AccessCase> result = new ArrayList<>();

        add(result, GET, "/api/v1/auth/me", all, (f, a) -> request("/api/v1/auth/me"));
        var publicAccess = new LinkedHashMap<>(all);
        publicAccess.put(ANONYMOUS, 200);
        add(result, POST, "/api/v1/auth/signin", publicAccess, (f, a) -> request("/api/v1/auth/signin",
                Map.of("login", "operator", "password", "operator")));
        add(result, GET, "/api/v1/incidents", all, (f, a) -> request("/api/v1/incidents"));
        add(result, POST, "/api/v1/incidents", incidentWrite,
                (f, a) -> request("/api/v1/incidents", f.incidentBody()));
        add(result, GET, "/api/v1/incidents/{id}", all,
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT")));
        add(result, PUT, "/api/v1/incidents/{id}", incidentWrite,
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT"), f.incidentUpdate()));
        add(result, POST, "/api/v1/incidents/{id}/status", status, (f, a) -> {
            String from = a == ANALYST ? "READY_FOR_ANALYSIS" : a == AGENT ? "READY_FOR_EXECUTION" : "DRAFT";
            String to = a == ANALYST ? "READY_FOR_EXECUTION"
                    : a == AGENT ? "PREPARATION_FOR_EXECUTION" : "READY_FOR_ANALYSIS";
            return request("/api/v1/incidents/" + f.incident(from) + "/status", Map.of("status", to));
        });
        add(result, PUT, "/api/v1/incidents/{id}/alien", analysts,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_ANALYSIS") + "/alien",
                        Map.of("alienId", f.alien())));
        add(result, POST, "/api/v1/incidents/{id}/alien-classification", analysts,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_ANALYSIS") + "/alien-classification"));
        add(result, POST, "/api/v1/incidents/{id}/threat-calculation", analysts,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_ANALYSIS") + "/threat-calculation"));
        add(result, PUT, "/api/v1/incidents/{id}/threat-level", analysts,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_ANALYSIS") + "/threat-level",
                        Map.of("threatLevel", 5)));
        add(result, PUT, "/api/v1/incidents/{id}/responsible", assign,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_EXECUTION") + "/responsible",
                        Map.of("userId", f.user(AGENT))));
        add(result, PUT, "/api/v1/incidents/{id}/executors", assign,
                (f, a) -> request("/api/v1/incidents/" + f.incident("READY_FOR_EXECUTION") + "/executors",
                        Map.of("userIds", List.of(f.user(AGENT)))));
        add(result, GET, "/api/v1/incidents/{id}/history", all,
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT") + "/history"));
        add(result, GET, "/api/v1/incidents/{id}/comments", all,
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT") + "/comments"));
        add(result, POST, "/api/v1/incidents/{id}/comments", created(comment),
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT") + "/comments",
                        Map.of("text", "Security comment")));
        add(result, GET, "/api/v1/incidents/{id}/cleanup-report", comment,
                (f, a) -> request("/api/v1/incidents/" + f.cleanupReport() + "/cleanup-report"));
        add(result, POST, "/api/v1/incidents/{id}/cleanup-report", created(cleaner),
                (f, a) -> request("/api/v1/incidents/" + f.incident("EXECUTING") + "/cleanup-report",
                        Map.of("description", "Security cleanup", "attachmentFileIds", List.of(f.file()))));
        add(result, POST, "/api/v1/incidents/{id}/cleanup-status", cleaner,
                (f, a) -> request("/api/v1/incidents/" + f.incident("EXECUTING") + "/cleanup-status",
                        Map.of("status", "PREPARATION")));
        add(result, GET, "/api/v1/aliens", alienRead, (f, a) -> request("/api/v1/aliens"));
        add(result, GET, "/api/v1/aliens/search", alienRead, (f, a) -> request("/api/v1/aliens/search?q=Security"));
        add(result, GET, "/api/v1/aliens/{id}", alienRead, (f, a) -> request("/api/v1/aliens/" + f.alien()));
        add(result, POST, "/api/v1/aliens", created(analysts), (f, a) -> request("/api/v1/aliens",
                Map.of("name", "Security alien", "description", "Security species", "threatLevel", 5,
                        "photoFileIds", List.of())));
        add(result, PUT, "/api/v1/aliens/{id}", analysts, (f, a) -> request("/api/v1/aliens/" + f.alien(),
                Map.of("name", "Security alien", "description", "Updated species", "threatLevel", 5,
                        "photoFileIds", List.of())));
        add(result, GET, "/api/v1/users/search", all, (f, a) -> request("/api/v1/users/search?q=agent"));
        add(result, POST, "/api/v1/users/batch", all, (f, a) -> request("/api/v1/users/batch",
                Map.of("ids", List.of(f.user(AGENT)))));
        add(result, GET, "/api/v1/files/{id}", fileRead, (f, a) -> request("/api/v1/files/" + f.file()));
        add(result, POST, "/api/v1/files/batch", fileRead, (f, a) -> request("/api/v1/files/batch",
                Map.of("ids", List.of(f.file()))));
        add(result, POST, "/api/v1/files", comment,
                (f, a) -> new PreparedRequest("/api/v1/files", f.image(), true, Map.of()));
        add(result, GET, "/api/v1/notifications", comment, (f, a) -> request("/api/v1/notifications"));
        add(result, GET, "/api/v1/notifications/unread-count", comment,
                (f, a) -> request("/api/v1/notifications/unread-count"));
        add(result, PATCH, "/api/v1/notifications/{id}/read", comment,
                (f, a) -> request("/api/v1/notifications/" + f.notification(a) + "/read"));
        add(result, GET, "/api/v1/monitoring/alerts", monitoring, (f, a) -> request("/api/v1/monitoring/alerts"));
        add(result, GET, "/api/v1/monitoring/alerts/{id}", monitoring,
                (f, a) -> request("/api/v1/monitoring/alerts/" + f.alert()));
        var integration = matrix(actors(), actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER,
                TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        integration.put(VALID_API_KEY, 201);
        integration.put(INVALID_API_KEY, 401);
        add(result, POST, "/api/v1/integration/monitoring/events", integration, (f, a) ->
                new PreparedRequest("/api/v1/integration/monitoring/events", Map.of("externalEventId", "SEC-INGEST",
                        "sourceSystem", "Security", "eventType", "UNIDENTIFIED_SIGHTING", "location", "Security",
                        "detectedAt", "2026-01-01T10:00:00Z", "description", "Security event"), false,
                        a == VALID_API_KEY || a == INVALID_API_KEY ? Map.of("X-Integration-Api-Key",
                                a == VALID_API_KEY ? "test-monitoring-api-key" : "invalid-security-api-key") : Map.of()));
        add(result, GET, "/api/v1/equipment", equipmentRead, (f, a) -> request("/api/v1/equipment"));
        add(result, POST, "/api/v1/equipment", created(equipmentWrite), (f, a) -> request("/api/v1/equipment",
                Map.of("type", "NEURALYZER", "model", "Security model", "serialNumber", "SEC-CREATE")));
        add(result, GET, "/api/v1/equipment/{id}", equipmentRead,
                (f, a) -> request("/api/v1/equipment/" + f.equipment()));
        add(result, PUT, "/api/v1/equipment/{id}", equipmentWrite,
                (f, a) -> request("/api/v1/equipment/" + f.equipment(),
                        Map.of("type", "NEURALYZER", "model", "Updated model", "serialNumber", "SEC-UPDATE")));
        add(result, GET, "/api/v1/equipment/{id}/history", equipmentRead,
                (f, a) -> request("/api/v1/equipment/" + f.equipment() + "/history"));
        add(result, GET, "/api/v1/equipment-movements", movementRead,
                (f, a) -> request("/api/v1/equipment-movements"));
        add(result, POST, "/api/v1/equipment-movements", created(movementWrite),
                (f, a) -> request("/api/v1/equipment-movements", f.movementBody()));
        add(result, GET, "/api/v1/equipment-movements/{id}", movementRead,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(a)));
        add(result, PUT, "/api/v1/equipment-movements/{id}", movementWrite,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(a), f.movementBody()));
        add(result, GET, "/api/v1/equipment-movements/{id}/history", movementRead,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(a) + "/history"));
        add(result, PATCH, "/api/v1/equipment-movements/{id}/status", movementWrite,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(a) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        add(result, GET, "/api/v1/tenders", tenderRead, (f, a) -> request("/api/v1/tenders"));
        add(result, POST, "/api/v1/tenders", created(tenderWrite),
                (f, a) -> request("/api/v1/tenders", f.tenderBody()));
        add(result, GET, "/api/v1/tenders/{id}", tenderRead,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", a)));
        add(result, PUT, "/api/v1/tenders/{id}", tenderWrite,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", a), f.tenderBody()));
        add(result, PATCH, "/api/v1/tenders/{id}/status", tenderWrite,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", a) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        add(result, GET, "/api/v1/tenders/{id}/history", tenderRead,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", a) + "/history"));
        add(result, GET, "/api/v1/tenders/{id}/participants", tenderRead,
                (f, a) -> request("/api/v1/tenders/" + f.tender("COLLECTING_OFFERS", a) + "/participants"));
        add(result, POST, "/api/v1/tenders/{id}/participants", created(tenderManage),
                (f, a) -> request("/api/v1/tenders/" + f.tender("COLLECTING_OFFERS", a) + "/participants",
                        Map.of("name", "New supplier", "proposal", "Security proposal")));
        add(result, PUT, "/api/v1/tenders/{id}/participants/{participantId}", tenderManage, (f, a) -> {
            long participant = f.participant("COLLECTING_OFFERS", "PARTICIPATING", a);
            return request("/api/v1/tenders/" + f.tender("COLLECTING_OFFERS", a) + "/participants/" + participant,
                    Map.of("name", "Updated supplier", "proposal", "Updated proposal"));
        });
        add(result, POST, "/api/v1/tenders/{id}/winner", tenderManage, (f, a) -> {
            long participant = f.participant("COLLECTING_OFFERS", "PARTICIPATING", a);
            return request("/api/v1/tenders/" + f.tender("COLLECTING_OFFERS", a) + "/winner",
                    Map.of("participantId", participant));
        });
        add(result, POST, "/api/v1/tenders/{id}/receipt", tenderWrite, (f, a) -> {
            f.participant("AWAITING_DELIVERY", "WINNER", a);
            return request("/api/v1/tenders/" + f.tender("AWAITING_DELIVERY", a) + "/receipt", Map.of("equipment",
                    List.of(Map.of("model", "Security delivered model", "serialNumber", "SEC-DELIVERED"))));
        });
        add(result, GET, "/api/v1/detention-requests", detentionRead, (f, a) -> request("/api/v1/detention-requests"));
        add(result, POST, "/api/v1/detention-requests", created(detentionCreate),
                (f, a) -> request("/api/v1/detention-requests", f.detentionBody()));
        add(result, GET, "/api/v1/detention-requests/{id}", detentionRead,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(a)));
        add(result, PUT, "/api/v1/detention-requests/{id}", detentionEdit,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(a), f.detentionBody()));
        add(result, PATCH, "/api/v1/detention-requests/{id}/status", detentionEdit,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(a) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        add(result, GET, "/api/v1/detention-requests/{id}/history", detentionRead,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(a) + "/history"));

        // Явный перечень: обнаружение новых операций не добавляет их в реестр автоматически.
        for (String suffix : List.of("by-alien", "by-event-type", "by-location", "by-status", "by-threat-level",
                "by-victim-count", "completed-at-to", "completed-count", "completion-duration", "created-count",
                "open-at-to", "stale", "total-at-to", "trend")) {
            analytics(result, "/api/v1/incidents/statistics/" + suffix, analytics);
        }
        for (String suffix : List.of("admitted-count", "awaiting-at-to", "by-alien", "by-assigned-term",
                "by-remaining-time", "by-status", "created-count", "custody-duration", "in-custody-at-to",
                "overdue-at-to", "released-count", "trend", "upcoming-releases")) {
            analytics(result, "/api/v1/detention-requests/statistics/" + suffix, analytics);
        }
        for (String suffix : List.of("available-at-to", "expected-deliveries-by-type", "inventory-by-type",
                "issued-at-to", "issued-count", "open-requests", "outstanding-by-incident", "received-count",
                "returned-count", "total-at-to", "trend")) {
            analytics(result, "/api/v1/equipment/statistics/" + suffix, analytics);
        }
        variant(result, "чужой тендер", PUT, "/api/v1/tenders/{id}", tenderManage,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", ADMIN), f.tenderBody()));
        variant(result, "чужая заявка", PUT, "/api/v1/equipment-movements/{id}", equipmentWrite,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(ADMIN), f.movementBody()));
        var detentionProcess = matrix(actors(ADMIN, PRISON_GUARD),
                actors(OPERATOR, ANALYST, AGENT, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, CLEANER));
        variant(result, "чужая заявка", PUT, "/api/v1/detention-requests/{id}", detentionProcess,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(ADMIN), f.detentionBody()));
        variant(result, "чужое уведомление скрыто", PATCH, "/api/v1/notifications/{id}/read", code(comment, 404),
                (f, a) -> request("/api/v1/notifications/"
                        + f.notification(a == OPERATOR ? ANALYST : OPERATOR) + "/read"));
        variant(result, "недопустимый статус инцидента", PUT, "/api/v1/incidents/{id}/alien", code(analysts, 400),
                (f, a) -> request("/api/v1/incidents/" + f.incident("DRAFT") + "/alien",
                        Map.of("alienId", f.alien())));
        variant(result, "отмена чужой заявки", PATCH, "/api/v1/equipment-movements/{id}/status", equipmentWrite,
                (f, a) -> request("/api/v1/equipment-movements/" + f.movement(ADMIN) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        variant(result, "отмена чужого тендера", PATCH, "/api/v1/tenders/{id}/status", tenderManage,
                (f, a) -> request("/api/v1/tenders/" + f.tender("NEED", ADMIN) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        variant(result, "отмена чужой заявки", PATCH, "/api/v1/detention-requests/{id}/status", detentionProcess,
                (f, a) -> request("/api/v1/detention-requests/" + f.detention(ADMIN) + "/status",
                        Map.of("status", "CANCELLED", "comment", "Security cancellation")));
        transition(result, "оператор отправляет на анализ", "DRAFT", "READY_FOR_ANALYSIS", incidentWrite);
        transition(result, "аналитик отправляет на выполнение", "READY_FOR_ANALYSIS", "READY_FOR_EXECUTION", analysts);
        transition(result, "агент начинает подготовку", "READY_FOR_EXECUTION", "PREPARATION_FOR_EXECUTION", assign);
        var responsible = matrix(actors(AGENT),
                actors(OPERATOR, ANALYST, ADMIN, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        transition(result, "назначенный агент начинает выполнение", "PREPARED_FOR_EXECUTION", "EXECUTING", responsible);
        transition(result, "назначенный агент завершает выполнение", "EXECUTING", "EXECUTION_COMPLETED", responsible);
        var nobody = matrix(actors(), actors(OPERATOR, ANALYST, ADMIN, AGENT, STOREKEEPER,
                TENDER_MANAGER, MANAGEMENT, PRISON_GUARD, CLEANER));
        for (String from : List.of("PREPARED_FOR_EXECUTION", "EXECUTING")) {
            variant(result, "посторонний агент, состояние " + from, POST, "/api/v1/incidents/{id}/status", nobody,
                    (f, a) -> request("/api/v1/incidents/" + f.incidentWithOtherResponsible(from) + "/status",
                            Map.of("status", from.equals("EXECUTING") ? "EXECUTION_COMPLETED" : "EXECUTING")));
        }
        return List.copyOf(result);
    }

    private static void analytics(List<AccessCase> result, String path, Map<Actor, Integer> expected) {
        add(result, GET, path, expected,
                (f, a) -> request(path + "?from=2025-01-01T00:00:00Z&to=2025-02-01T00:00:00Z"));
    }

    private static void transition(List<AccessCase> result, String name, String from, String to,
                                    Map<Actor, Integer> expected) {
        variant(result, name, POST, "/api/v1/incidents/{id}/status", expected,
                (f, a) -> request("/api/v1/incidents/" + f.incident(from) + "/status", Map.of("status", to)));
    }

    private static void add(List<AccessCase> result, RequestMethod method, String path,
                            Map<Actor, Integer> expected, Preparation prepare) {
        var operation = new Operation(method, path);
        result.add(new AccessCase(operation.toString(), operation, prepare, Map.copyOf(expected)));
    }

    private static PreparedRequest request(String path) { return request(path, null); }
    private static PreparedRequest request(String path, Object body) { return new PreparedRequest(path, body); }
    private static Actor[] actors(Actor... actors) { return actors; }

    private static Map<Actor, Integer> matrix(Actor[] allowed, Actor[] denied) {
        var result = new LinkedHashMap<>(expect(200, allowed));
        merge(result, expect(403, denied));
        merge(result, expect(401, ANONYMOUS));
        return result;
    }

    private static Map<Actor, Integer> created(Map<Actor, Integer> original) {
        return code(original, 201);
    }

    private static Map<Actor, Integer> code(Map<Actor, Integer> original, int successCode) {
        var result = new LinkedHashMap<Actor, Integer>();
        original.forEach((actor, code) -> result.put(actor, code == 200 ? successCode : code));
        return result;
    }

    private static void variant(List<AccessCase> result, String name, RequestMethod method, String path,
                                Map<Actor, Integer> expected, Preparation prepare) {
        var operation = new Operation(method, path);
        result.add(new AccessCase(operation + " — " + name, operation, prepare, Map.copyOf(expected)));
    }

    static void merge(Map<Actor, Integer> target, Map<Actor, Integer> values) {
        values.forEach((actor, code) -> {
            if (target.putIfAbsent(actor, code) != null) {
                throw new IllegalArgumentException("Пересечение ожиданий: " + actor);
            }
        });
    }

    /** Проверка выполняется как JUnit-итерация, чтобы дефекты реестра были видны в Allure. */
    static List<String> defects(Set<Operation> actual, List<AccessCase> cases, Set<String> accounts) {
        List<String> errors = new ArrayList<>();
        Set<Operation> configured = cases.stream().map(AccessCase::operation).collect(Collectors.toSet());
        if (actual.isEmpty()) {
            errors.add("Spring MVC не обнаружил ни одной операции приложения");
        }
        Set<Operation> missing = new TreeSet<>(actual);
        missing.removeAll(configured);
        missing.forEach(operation -> errors.add("Нет записи: " + operation));
        Set<Operation> stale = new TreeSet<>(configured);
        stale.removeAll(actual);
        stale.forEach(operation -> errors.add("Нет обработчика: " + operation));
        Set<String> ids = new TreeSet<>();
        Set<String> required = Arrays.stream(Role.values()).map(Enum::name).collect(Collectors.toSet());
        required.add(Actor.ANONYMOUS.name());
        for (Role role : Role.values()) {
            if (!accounts.contains(role.name())) {
                errors.add("Нет учетной записи: " + role);
            }
        }
        for (AccessCase scenario : cases) {
            if (!ids.add(scenario.id())) {
                errors.add("Повтор ID сценария: " + scenario.id());
            }
            Set<String> absent = new TreeSet<>(required);
            if (scenario.operation().method() == POST
                    && scenario.operation().path().equals("/api/v1/integration/monitoring/events")) {
                absent.add(VALID_API_KEY.name());
                absent.add(INVALID_API_KEY.name());
            }
            scenario.expected().keySet().forEach(actor -> absent.remove(actor.name()));
            absent.forEach(actor -> errors.add(scenario.id() + ": нет ожидания для " + actor));
            if (scenario.prepare() == null) {
                errors.add(scenario.id() + ": нет подготовки запроса");
            }
            scenario.expected().forEach((actor, code) -> {
                if (code == null || code < 100 || code > 599) {
                    errors.add(scenario.id() + ": неверный HTTP-код для " + actor);
                }
            });
        }
        return errors;
    }

    static Map<Actor, Integer> expect(int code, Actor... actors) {
        Map<Actor, Integer> result = new LinkedHashMap<>();
        for (Actor actor : actors) {
            if (result.putIfAbsent(actor, code) != null) {
                throw new IllegalArgumentException("Повтор ожидания для " + actor);
            }
        }
        return result;
    }

    static List<String> requestDefects(Operation operation, PreparedRequest request) {
        var uri = java.net.URI.create(request.path());
        if (uri.isAbsolute() || uri.getRawAuthority() != null || uri.getRawFragment() != null
                || !org.springframework.web.util.pattern.PathPatternParser.defaultInstance.parse(operation.path())
                .matches(org.springframework.http.server.PathContainer.parsePath(uri.getRawPath()))) {
            return List.of("Подготовленный URL не соответствует операции " + operation);
        }
        if (request.multipart() && !(request.body() instanceof byte[])) {
            return List.of("Multipart-запрос должен содержать байты файла");
        }
        return List.of();
    }
}
