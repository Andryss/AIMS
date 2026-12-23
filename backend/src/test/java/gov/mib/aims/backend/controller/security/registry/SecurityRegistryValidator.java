package gov.mib.aims.backend.controller.security.registry;

import gov.mib.aims.backend.controller.security.model.SecurityActor;
import gov.mib.aims.backend.controller.security.model.SecurityRequest;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SecurityRegistryValidator {
    private final RequestMappingHandlerMapping mappings;

    public SecurityRegistryValidator(RequestMappingHandlerMapping mappings) {
        this.mappings = mappings;
    }

    /** Проверяет конфигурацию сценариев, ожидания ролей и существование обработчиков. */
    public List<String> validate(List<SecurityScenario<?>> scenarios) {
        List<String> errors = new ArrayList<>();
        Set<SecurityScenario.Endpoint> endpoints = applicationEndpoints();
        Set<SecurityScenario.Endpoint> registered = new HashSet<>();
        Set<String> names = new HashSet<>();
        if (scenarios.isEmpty()) {
            errors.add("В реестре нет сценариев");
        }
        if (endpoints.isEmpty()) {
            errors.add("Spring MVC не обнаружил эндпоинты приложения");
        }
        for (Role role : Role.values()) {
            try {
                SecurityActor.valueOf(role.name());
            } catch (IllegalArgumentException error) {
                errors.add("Нет учётной записи для роли " + role);
            }
        }
        for (SecurityScenario<?> scenario : scenarios) {
            registered.add(scenario.endpoint());
            if (!names.add(scenario.name())) {
                errors.add("Повтор имени сценария: " + scenario.name());
            }
            if (!endpoints.contains(scenario.endpoint())) {
                errors.add(scenario.name() + ": нет обработчика " + scenario.endpoint());
            }
            if (scenario.prepareData() == null) {
                errors.add(scenario.name() + ": не задана подготовка данных");
            }
            if (scenario.request() == null) {
                errors.add(scenario.name() + ": не задан запрос");
            }
            checkExpectedStatuses(scenario, errors);
        }
        endpoints.stream().filter(endpoint -> !registered.contains(endpoint))
                .sorted(java.util.Comparator.comparing(SecurityScenario.Endpoint::toString))
                .forEach(endpoint -> errors.add("Нет сценария для " + endpoint));
        return List.copyOf(errors);
    }

    private void checkExpectedStatuses(SecurityScenario<?> scenario, List<String> errors) {
        for (SecurityActor actor : SecurityActor.values()) {
            Integer status = scenario.expectedStatuses().get(actor);
            if (status == null) {
                errors.add(scenario.name() + ": нет ожидания для " + actor);
            }
            else if (status < 100 || status > 599) {
                errors.add(scenario.name() + ": неверный HTTP-код для " + actor + ": " + status);
            }
        }
    }

    private Set<SecurityScenario.Endpoint> applicationEndpoints() {
        Set<SecurityScenario.Endpoint> endpoints = new HashSet<>();
        Map<RequestMappingInfo, HandlerMethod> handlers = mappings.getHandlerMethods();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlers.entrySet()) {
            if (!entry.getValue().getBeanType().getPackageName().startsWith("gov.mib.aims.backend")) {
                continue;
            }
            Set<RequestMethod> methods = entry.getKey().getMethodsCondition().getMethods();
            if (methods.isEmpty()) {
                methods = EnumSet.allOf(RequestMethod.class);
            }
            for (RequestMethod method : methods) {
                for (String path : entry.getKey().getPatternValues()) {
                    endpoints.add(new SecurityScenario.Endpoint(HttpMethod.valueOf(method.name()), path));
                }
            }
        }
        return endpoints;
    }

    /** Только проверка маршрута; сам запрос отправляет SecurityHttpClient по HTTP. */
    public void assertExpectedEndpointSelected(SecurityRequest request, HttpHeaders authentication) throws Exception {
        MockHttpServletRequest probe = new MockHttpServletRequest(
                request.endpoint().method().name(), request.uri().getRawPath());
        authentication.forEach((name, values) -> values.forEach(value -> probe.addHeader(name, value)));
        if (request.contentType() != null) {
            probe.setContentType(request.contentType().toString());
        }
        ServletRequestPathUtils.parseAndCache(probe);
        mappings.getHandler(probe);
        AllureTestDataWriter.equal("Запрос направлен в заявленный эндпоинт", request.endpoint().path(),
                probe.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
    }
}
