package gov.mib.aims.backend.controller.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.support.AllureTestDataWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.Actor;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.Operation;
import static gov.mib.aims.backend.controller.security.SecurityAccessCases.PreparedRequest;

/** Реальный HTTP и безопасные снимки, без состояния авторизации между запросами. */
final class SecurityHttpClient {
    private static final Pattern SECRET = Pattern.compile(".*(password|token|secret|authorization|api[-_]?key).*",
            Pattern.CASE_INSENSITIVE);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapperWrapper mapper;

    SecurityHttpClient(ObjectMapperWrapper mapper) { this.mapper = mapper; }

    String signIn(String base, Actor actor) throws Exception {
        var account = SecurityFixtures.account(actor);
        var request = HttpRequest.newBuilder(URI.create(base + "/api/v1/auth/signin"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(
                        Map.of("login", account.login(), "password", account.password())))).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Вход " + actor + ": HTTP " + response.statusCode());
        }
        JsonNode token = mapper.readTree(response.body()).get("accessToken");
        if (token == null || !token.isTextual() || token.asText().isBlank()) {
            throw new IllegalStateException("Вход " + actor + ": сервер не вернул access token");
        }
        return token.asText();
    }

    HttpResponse<byte[]> send(String base, Operation operation, PreparedRequest data, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base + data.path())).timeout(Duration.ofSeconds(10));
        data.headers().forEach(request::header);
        if (token != null) { request.header("Authorization", "Bearer " + token); }
        byte[] body = new byte[0];
        if (data.multipart()) {
            byte[] image = (byte[]) data.body();
            byte[] prefix = ("--SecurityBoundary\r\nContent-Disposition: form-data; name=\"file\"; "
                    + "filename=\"security.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8);
            var bytes = new java.io.ByteArrayOutputStream();
            bytes.write(prefix);
            bytes.write(image);
            bytes.write("\r\n--SecurityBoundary--\r\n".getBytes(StandardCharsets.UTF_8));
            body = bytes.toByteArray();
            request.header("Content-Type", "multipart/form-data; boundary=SecurityBoundary");
        } else if (data.body() != null) {
            body = mapper.writeValueAsString(data.body()).getBytes(StandardCharsets.UTF_8);
            request.header("Content-Type", "application/json");
        }
        request.method(operation.method().name(), HttpRequest.BodyPublishers.ofByteArray(body));
        boolean signIn = operation.path().equals("/api/v1/auth/signin");
        AllureTestDataWriter.snapshot("HTTP-запрос", Map.of("method", operation.method(), "path", data.path(),
                "headers", safeHeaders(data.headers()), "body", signIn ? "[REDACTED]"
                        : data.multipart() ? "image/png, " + ((byte[]) data.body()).length + " bytes"
                        : safeJson(data.body() == null ? "null" : mapper.writeValueAsString(data.body()))));
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        String type = response.headers().firstValue("Content-Type").orElse("");
        AllureTestDataWriter.snapshot("HTTP-ответ", Map.of("status", response.statusCode(), "contentType", type,
                "size", response.body().length, "body", signIn ? "[REDACTED]"
                        : type.contains("json") && response.body().length < 65536
                        ? safeJson(new String(response.body(), StandardCharsets.UTF_8)) : "Содержимое не включено"));
        return response;
    }

    private Map<String, String> safeHeaders(Map<String, String> headers) {
        var safe = new java.util.LinkedHashMap<String, String>();
        headers.forEach((name, value) -> safe.put(name, SECRET.matcher(name).matches() ? "[REDACTED]" : value));
        return safe;
    }

    Object safeJson(String json) {
        try {
            JsonNode tree = mapper.readTree(json);
            redact(tree);
            return tree;
        } catch (Exception error) {
            return "Неструктурированное содержимое не включено";
        }
    }

    private void redact(JsonNode node) {
        if (node instanceof ObjectNode object) {
            var names = new java.util.ArrayList<String>();
            object.fieldNames().forEachRemaining(names::add);
            for (String name : names) {
                if (SECRET.matcher(name).matches()) { object.put(name, "[REDACTED]"); }
                else { redact(object.get(name)); }
            }
        } else if (node != null && node.isArray()) { node.forEach(this::redact); }
    }
}
