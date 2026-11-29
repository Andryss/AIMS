package gov.mib.aims.backend.controller.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMethod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Контракты инфраструктуры: пропущенное покрытие и секреты не должны теряться в отчете. */
class SecurityRegistryTest {
    private final AccessCase known = cases().get(0);

    @Test
    void detectsEndpointNotMentionedInRegistryOrOpenApi() {
        var added = new Operation(RequestMethod.GET, "/new-controller/undocumented");
        assertThat(defects(Set.of(known.operation(), added), List.of(known), SecurityFixtures.accountRoles()))
                .anyMatch(error -> error.contains("Нет записи") && error.contains(added.path()));
    }

    @Test
    void detectsRemovedHandlerAndRefusesEmptyDiscovery() {
        var errors = defects(Set.of(), List.of(known), SecurityFixtures.accountRoles());
        assertThat(errors).anyMatch(error -> error.contains("ни одной операции"));
        assertThat(errors).anyMatch(error -> error.contains("Нет обработчика"));
    }

    @Test
    void refusesMissingRoleAndAnonymousExpectation() {
        var expected = new HashMap<>(known.expected());
        expected.remove(Actor.ADMIN);
        expected.remove(Actor.ANONYMOUS);
        var incomplete = new AccessCase(known.id(), known.operation(), known.prepare(), expected);
        var errors = defects(Set.of(known.operation()), List.of(incomplete), SecurityFixtures.accountRoles());
        assertThat(errors).anyMatch(error -> error.contains("нет ожидания для ADMIN"));
        assertThat(errors).anyMatch(error -> error.contains("нет ожидания для ANONYMOUS"));
    }

    @Test
    void requiresAnAccountForEachProductionRole() {
        var accounts = new HashSet<>(SecurityFixtures.accountRoles());
        accounts.remove("CLEANER");
        assertThat(defects(Set.of(known.operation()), List.of(known), accounts))
                .anyMatch(error -> error.contains("Нет учетной записи: CLEANER"));
    }

    @Test
    void rejectsDuplicateScenarioIdsButAllowsDifferentScenariosForOneOperation() {
        assertThat(defects(Set.of(known.operation()), List.of(known, known), SecurityFixtures.accountRoles()))
                .anyMatch(error -> error.contains("Повтор ID"));
        var second = new AccessCase("same operation, another owner", known.operation(), known.prepare(), known.expected());
        assertThat(defects(Set.of(known.operation()), List.of(known, second), SecurityFixtures.accountRoles())).isEmpty();
    }

    @Test
    void rejectsOverlappingExpectedResponseGroups() {
        assertThatThrownBy(() -> expect(200, Actor.ADMIN, Actor.ADMIN)).isInstanceOf(IllegalArgumentException.class);
        var expected = expect(200, Actor.ADMIN);
        assertThatThrownBy(() -> merge(expected, expect(403, Actor.ADMIN)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidStatusAndMissingPreparation() {
        var expected = new HashMap<>(known.expected());
        expected.put(Actor.ADMIN, 999);
        var malformed = new AccessCase("malformed", known.operation(), null, expected);
        var errors = defects(Set.of(known.operation()), List.of(malformed), SecurityFixtures.accountRoles());
        assertThat(errors).anyMatch(error -> error.contains("неверный HTTP-код"));
        assertThat(errors).anyMatch(error -> error.contains("нет подготовки"));
    }

    @Test
    void redactsNestedSecretsBeforeTheyReachAllureAttachments() {
        var http = new SecurityHttpClient(new ObjectMapperWrapper(new ObjectMapper()));
        String result = http.safeJson("""
                {"visible":"ok","PASSWORD":"private-password","items":[{"accessToken":"jwt-secret",
                "Authorization":"Bearer abc","X-Integration-Api-Key":"integration-secret"}]}
                """).toString();
        assertThat(result).contains("ok", "[REDACTED]")
                .doesNotContain("private-password", "jwt-secret", "Bearer abc", "integration-secret");
        assertThat(http.safeJson("unstructured secret response").toString()).doesNotContain("secret response");
    }

    @Test
    void refusesToTestAnotherRouteUnderTheRegisteredOperationName() {
        assertThat(requestDefects(new Operation(RequestMethod.GET, "/api/v1/incidents/{id}"),
                new PreparedRequest("/api/v1/tenders/1", null))).isNotEmpty();
        assertThat(requestDefects(new Operation(RequestMethod.GET, "/api/v1/incidents/{id}"),
                new PreparedRequest("/api/v1/incidents/42?page=0", null))).isEmpty();
    }

    @Test
    void integrationRequiresBothValidAndInvalidApiKeyExpectations() {
        var scenario = cases().stream().filter(item -> item.operation().path()
                .equals("/api/v1/integration/monitoring/events")).findFirst().orElseThrow();
        for (Actor omitted : List.of(Actor.VALID_API_KEY, Actor.INVALID_API_KEY)) {
            var expected = new HashMap<>(scenario.expected());
            expected.remove(omitted);
            var incomplete = new AccessCase(scenario.id(), scenario.operation(), scenario.prepare(), expected);
            assertThat(defects(Set.of(scenario.operation()), List.of(incomplete), SecurityFixtures.accountRoles()))
                    .anyMatch(error -> error.contains(omitted.name()));
        }
    }

    @Test
    void staticRouteCannotMasqueradeAsMatchingPathVariableRoute() throws Exception {
        try (var context = new org.springframework.web.context.support.StaticWebApplicationContext()) {
            context.setServletContext(new org.springframework.mock.web.MockServletContext());
            context.refresh();
            var mappings = new org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping();
            mappings.setApplicationContext(context);
            mappings.afterPropertiesSet();
            var controller = new MappingTarget();
            for (String path : List.of("/api/v1/aliens/{id}", "/api/v1/aliens/search")) {
                var info = org.springframework.web.servlet.mvc.method.RequestMappingInfo.paths(path)
                        .methods(RequestMethod.GET).options(mappings.getBuilderConfiguration()).build();
                mappings.registerMapping(info, controller, MappingTarget.class.getMethod("handle"));
            }
            var operation = new Operation(RequestMethod.GET, "/api/v1/aliens/{id}");
            assertThat(SecurityRequestMapping.defects(operation,
                    new PreparedRequest("/api/v1/aliens/search?q=Security", null), mappings)).isNotEmpty();
            assertThat(SecurityRequestMapping.defects(operation,
                    new PreparedRequest("/api/v1/aliens/42?q=Security", null), mappings)).isEmpty();
        }
    }

    static class MappingTarget {
        public void handle() { }
    }
}
