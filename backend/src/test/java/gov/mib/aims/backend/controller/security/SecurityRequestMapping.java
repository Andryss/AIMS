package gov.mib.aims.backend.controller.security;

import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.util.List;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.servlet.HandlerMapping;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.Operation;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.PreparedRequest;

/** Проверяет, что подготовленный URL действительно выбирает заявленную MVC-операцию. */
final class SecurityRequestMapping {
    private SecurityRequestMapping() { }

    static List<String> defects(Operation operation, PreparedRequest request,
                                RequestMappingHandlerMapping mappings) throws Exception {
        return defects(operation, request, mappings, null);
    }

    static List<String> defects(Operation operation, PreparedRequest request,
                                RequestMappingHandlerMapping mappings, String token) throws Exception {
        List<String> errors = SecurityAccessCases.requestDefects(operation, request);
        if (!errors.isEmpty()) { return errors; }
        var uri = java.net.URI.create(request.path());
        // Только разрешение маршрута: запрос выполняется отдельно настоящим HttpClient.
        var probe = new MockHttpServletRequest(operation.method().name(), uri.getRawPath());
        probe.setQueryString(uri.getRawQuery());
        var query = org.springframework.web.util.UriComponentsBuilder.fromUriString(request.path()).build()
                .getQueryParams();
        query.forEach((key, values) -> probe.addParameter(
                java.net.URLDecoder.decode(key, java.nio.charset.StandardCharsets.UTF_8), values.stream()
                        .map(value -> value == null ? "" : java.net.URLDecoder.decode(value,
                                java.nio.charset.StandardCharsets.UTF_8)).toArray(String[]::new)));
        request.headers().forEach(probe::addHeader);
        if (token != null) { probe.addHeader("Authorization", "Bearer " + token); }
        if (request.multipart()) { probe.setContentType("multipart/form-data; boundary=SecurityBoundary"); }
        else if (request.body() != null) { probe.setContentType("application/json"); }
        ServletRequestPathUtils.parseAndCache(probe);
        var handler = mappings.getHandler(probe);
        Object selected = probe.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return handler != null && operation.path().equals(String.valueOf(selected)) ? List.of()
                : List.of("Spring MVC выбрал другой обработчик: " + selected + "; ожидался " + operation);
    }
}
