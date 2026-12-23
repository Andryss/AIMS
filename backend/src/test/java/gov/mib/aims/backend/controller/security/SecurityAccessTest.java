package gov.mib.aims.backend.controller.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.BackendApplication;
import gov.mib.aims.backend.BaseDbTest;
import gov.mib.aims.backend.config.StorageProperties;
import gov.mib.aims.backend.config.IntegrationMonitoringProperties;
import gov.mib.aims.backend.controller.security.cases.SecurityAccessCases;
import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.http.SecurityAuthentication;
import gov.mib.aims.backend.controller.security.http.SecurityHttpClient;
import gov.mib.aims.backend.controller.security.model.SecurityActor;
import gov.mib.aims.backend.controller.security.model.SecurityRequest;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.controller.security.registry.SecurityRegistryValidator;
import gov.mib.aims.backend.services.file.FileStorage;
import gov.mib.aims.backend.support.AllureRunMetadataExtension;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import gov.mib.aims.backend.support.ParentSuite;
import io.qameta.allure.Allure;
import io.qameta.allure.jupiter.AllureJupiter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import javax.sql.DataSource;

@SpringBootTest(classes = BackendApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith({AllureJupiter.class, AllureRunMetadataExtension.class})
@ParentSuite("Тестирование безопасности и прав доступа")
@DisplayName("Проверка доступа к API по ролям")
@Execution(ExecutionMode.SAME_THREAD)
public class SecurityAccessTest extends BaseDbTest {
    @Autowired private StorageProperties storageProperties;
    @Autowired private IntegrationMonitoringProperties integrationProperties;
    @Autowired private FileStorage fileStorage;
    @Autowired private ObjectMapper json;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;
    @LocalServerPort private int port;

    private SecurityHttpClient http;
    private SecurityAuthentication authentication;
    private SecurityRegistryValidator registry;
    private List<SecurityScenario<?>> scenarios;
    private List<String> registryErrors;

    private sealed interface Invocation permits RegistryCheck, ScenarioCheck {
    }
    private record RegistryCheck() implements Invocation {
        @Override
        public String toString() {
            return "Проверка реестра";
        }
    }
    private record ScenarioCheck(SecurityScenario<?> scenario, SecurityActor actor) implements Invocation {
        @Override
        public String toString() {
            return scenario.name() + " | " + actor;
        }
    }

    @BeforeAll
    public void prepareClient(@Autowired DataSource dataSource) throws Exception {
        http = new SecurityHttpClient("http://localhost:" + port, json);
        authentication = new SecurityAuthentication(http, json, integrationProperties.getApiKey());
        registry = new SecurityRegistryValidator(mappings);
        try (Connection connection = dataSource.getConnection()) {
            System.setProperty("aims.test.environment.PostgreSQL",
                    connection.getMetaData().getDatabaseProductVersion());
        }
    }

    @BeforeEach
    public void prepareStorage(@TempDir Path directory) {
        storageProperties.setBasePath(directory.toString());
    }

    public Stream<Invocation> accessChecks() {
        try {
            scenarios = SecurityAccessCases.cases();
            registryErrors = registry.validate(scenarios);
        } catch (IllegalArgumentException error) {
            scenarios = List.of();
            registryErrors = List.of(error.getMessage());
        }
        Stream<Invocation> registryCheck = Stream.of(new RegistryCheck());
        if (!registryErrors.isEmpty()) {
            return registryCheck;
        }
        Stream<Invocation> requests = scenarios.stream().flatMap(scenario ->
                Arrays.stream(SecurityActor.values()).map(actor -> new ScenarioCheck(scenario, actor)));
        return Stream.concat(registryCheck, requests);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("accessChecks")
    public void endpointAccessMatchesRegistry(Invocation invocation) throws Exception {
        configureAllure(invocation);
        if (invocation instanceof RegistryCheck) {
            Allure.feature("Реестр прав доступа");
            AllureTestDataWriter.snapshot("Эндпоинты реестра", scenarios.stream()
                    .map(scenario -> scenario.endpoint().toString()).toList());
            assertRegistryValid();
            return;
        }
        ScenarioCheck check = (ScenarioCheck) invocation;
        SecurityScenario<?> scenario = check.scenario();
        SecurityActor actor = check.actor();
        Allure.feature(scenario.feature());
        Allure.story(scenario.name());
        Allure.parameter("HTTP-метод", scenario.endpoint().method().name());
        Allure.parameter("URL", scenario.endpoint().path());
        Allure.parameter("Роль / аутентификация", actor.name());

        assertRegistryValid();
        SecurityRequest request = Allure.step("Подготовить данные", () -> prepareRequest(scenario));
        String authenticationStep = switch (actor) {
            case ANONYMOUS -> "Использовать запрос без аутентификации";
            case INTEGRATION -> "Использовать API-ключ интеграции";
            default -> "Войти под ролью " + actor;
        };
        HttpHeaders headers = Allure.step(authenticationStep,
                () -> authentication.headersFor(actor));
        ResponseEntity<byte[]> response = Allure.step("Выполнить HTTP-запрос", () -> {
            registry.assertExpectedEndpointSelected(request, headers);
            return http.send(request, headers);
        });
        AllureTestDataWriter.equal("HTTP-код ответа", scenario.expectedStatuses().get(actor),
                response.getStatusCode().value());
    }

    private void assertRegistryValid() {
        AllureTestDataWriter.equal("Проверить корректность заполнения реестра", List.of(), registryErrors);
    }

    private <D> SecurityRequest prepareRequest(SecurityScenario<D> scenario) throws Exception {
        D data = scenario.prepareData().prepare(new SecurityTestData(jdbcTemplate, fileStorage));
        SecurityRequest.Builder request = SecurityRequest.to(scenario.endpoint());
        scenario.request().accept(data, request);
        return request.build();
    }

    private void configureAllure(Invocation invocation) throws Exception {
        String identityKey = invocation instanceof ScenarioCheck check
                ? check.scenario().endpoint() + "|" + check : "registry";
        String identity = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((getClass().getName() + "|" + identityKey).getBytes(StandardCharsets.UTF_8)));
        Allure.getLifecycle().updateTest(result -> {
            result.setName(invocation.toString());
            result.setHistoryId(identity);
            result.setTestCaseId(identity);
            result.getParameters().clear();
        });
    }
}
