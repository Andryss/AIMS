package gov.mib.aims.backend.controller.security.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Вложения фактического HTTP-запроса и ответа; данные входа и секретные заголовки скрыты. */
public class SecurityHttpReport {
    private static final Set<String> SECRET_HEADERS = Set.of(
            "authorization", "proxy-authorization", "cookie", "set-cookie", "x-integration-api-key");
    private final ObjectMapper json;

    public SecurityHttpReport(ObjectMapper json) {
        this.json = json;
    }

    public void request(HttpRequest request, byte[] body) {
        AllureTestDataWriter.snapshot("HTTP-запрос", Map.of(
                "method", request.getMethod().name(), "url", request.getURI().toString(),
                "headers", visibleHeaders(request.getHeaders()),
                "body", visibleBody(request.getURI(), request.getHeaders().getContentType(), body)));
    }

    public void response(URI uri, ResponseEntity<byte[]> response) {
        byte[] body = response.getBody() == null ? new byte[0] : response.getBody();
        AllureTestDataWriter.snapshot("HTTP-ответ", Map.of(
                "status", response.getStatusCode().value(), "headers", visibleHeaders(response.getHeaders()),
                "size", body.length, "body", visibleBody(uri, response.getHeaders().getContentType(), body)));
    }

    private Map<String, List<String>> visibleHeaders(HttpHeaders headers) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        headers.forEach((name, values) -> result.put(name,
                SECRET_HEADERS.contains(name.toLowerCase(Locale.ROOT)) ? List.of("[REDACTED]") : values));
        return result;
    }

    private Object visibleBody(URI uri, MediaType contentType, byte[] body) {
        if (uri.getPath().equals("/api/v1/auth/signin")) {
            return "[REDACTED]";
        }
        if (body.length == 0) {
            return "Без тела";
        }
        if (contentType != null && contentType.getSubtype().contains("json") && body.length < 65536) {
            try {
                return json.readTree(body);
            } catch (Exception error) {
                return "Некорректный JSON не включён в отчёт";
            }
        }
        return "Бинарное или multipart-тело: " + body.length + " байт";
    }
}
