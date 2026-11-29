package gov.mib.aims.backend.controller.security;

import gov.mib.aims.backend.BackendApplication;
import gov.mib.aims.backend.BaseDbTest;
import gov.mib.aims.backend.support.AllureRunMetadataExtension;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import gov.mib.aims.backend.config.StorageProperties;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.services.file.FileStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.boot.test.web.server.LocalServerPort;
import javax.sql.DataSource;
import java.nio.file.Path;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.jupiter.AllureJupiter;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static gov.mib.aims.backend.controller.security.SecurityAccessCases.*;

/** Один алгоритм проверки всего REST API по настоящему HTTP и независимому реестру. */
@SpringBootTest(classes = BackendApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith({AllureJupiter.class, AllureRunMetadataExtension.class})
@Epic("Безопасность и права доступа")
@Execution(ExecutionMode.SAME_THREAD)
class SecurityAccessTest extends BaseDbTest {

    @Autowired
    private StorageProperties storageProperties;
    @Autowired
    private FileStorage fileStorage;
    @Autowired
    private ObjectMapperWrapper mapper;
    @Autowired
    private org.springframework.context.ApplicationContext context;
    @LocalServerPort
    private int port;
    private SecurityHttpClient http;

    @BeforeAll
    void prepareClient(@Autowired DataSource dataSource) throws Exception {
        http = new SecurityHttpClient(mapper);
        try (var connection = dataSource.getConnection()) {
            System.setProperty("aims.test.environment.PostgreSQL",
                    connection.getMetaData().getDatabaseProductVersion());
        }
    }

    @BeforeEach
    void prepareStorage(@TempDir Path directory) {
        storageProperties.setBasePath(directory.toString());
    }

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    record Check(AccessCase scenario, Actor actor, List<String> defects) {
        @Override
        public String toString() {
            return scenario == null ? "Полнота реестра доступа"
                    : scenario.id() + " | " + actor;
        }
    }

    Stream<Check> accessChecks() {
        Set<Operation> actual = new TreeSet<>();
        List<String> discoveryErrors = new java.util.ArrayList<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (handler.getBeanType().getPackageName().startsWith("gov.mib.aims.backend")) {
                if (mapping.getMethodsCondition().getMethods().isEmpty()) {
                    discoveryErrors.add("Не объявлен HTTP-метод: " + mapping.getPatternValues());
                }
                mapping.getMethodsCondition().getMethods().forEach(method ->
                        mapping.getPatternValues().forEach(path -> actual.add(new Operation(method, path))));
            }
        });
        List<AccessCase> registry;
        try {
            registry = cases();
        } catch (IllegalArgumentException error) {
            discoveryErrors.add("Ошибка конфигурации реестра: " + error.getMessage());
            registry = List.of();
        }
        discoveryErrors.addAll(defects(actual, registry,
                SecurityFixtures.accountRoles()));
        Stream<Check> guard = Stream.of(new Check(null, null, discoveryErrors));
        return discoveryErrors.isEmpty() ? Stream.concat(guard, registry.stream().flatMap(scenario ->
                scenario.expected().keySet().stream().sorted()
                        .map(actor -> new Check(scenario, actor, List.of())))) : guard;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("accessChecks")
    void endpointAccessMatchesRegistry(Check check) throws Exception {
        String identity = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest((getClass().getName() + "|" + check).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Allure.getLifecycle().updateTest(result -> {
            result.setName(check.toString());
            result.setHistoryId(identity);
            result.setTestCaseId(identity);
        });
        if (check.scenario() == null) {
            Allure.feature("Реестр операций и ролей");
            AllureTestDataWriter.snapshot("Дефекты реестра", check.defects());
            AllureTestDataWriter.equal("Реестр покрывает все операции и роли", List.of(), check.defects());
            return;
        }
        var scenario = check.scenario();
        Allure.feature(scenario.operation().toString());
        Allure.story(scenario.id());
        Allure.parameter("Сценарий", scenario.id());
        Allure.parameter("Роль / аутентификация", check.actor().name());
        var fixtures = new SecurityFixtures(jdbcTemplate, fileStorage, context);
        PreparedRequest request = Allure.step("Подготовить корректные данные и запрос",
                () -> scenario.prepare().prepare(fixtures, check.actor()));
        AllureTestDataWriter.equal("Запрос соответствует зарегистрированной операции", List.of(),
                requestDefects(scenario.operation(), request));
        String base = "http://localhost:" + port;
        String token = SecurityFixtures.accountRoles().contains(check.actor().name())
                ? Allure.step("Войти под ролью " + check.actor(), () -> http.signIn(base, check.actor())) : null;
        AllureTestDataWriter.equal("Spring MVC выбирает заявленный обработчик", List.of(),
                SecurityRequestMapping.defects(scenario.operation(), request, mappings, token));
        var response = Allure.step("Выполнить HTTP-запрос",
                () -> http.send(base, scenario.operation(), request, token));
        AllureTestDataWriter.equal("HTTP-код ответа", scenario.expected().get(check.actor()), response.statusCode());
        if (scenario.operation().path().endsWith("/history") && response.statusCode() == 200) {
            AllureTestDataWriter.equal("История содержит подготовленный снимок", true,
                    mapper.readTree(new String(response.body(), java.nio.charset.StandardCharsets.UTF_8))
                            .path("totalElements").asLong() > 0);
        }
    }
}
