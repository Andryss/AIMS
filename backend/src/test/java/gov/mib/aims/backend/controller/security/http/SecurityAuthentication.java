package gov.mib.aims.backend.controller.security.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.controller.security.model.SecurityActor;
import gov.mib.aims.backend.controller.security.model.SecurityRequest;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import static org.springframework.http.HttpMethod.POST;

public class SecurityAuthentication {
    private final SecurityHttpClient http;
    private final ObjectMapper json;
    private final String integrationApiKey;

    public SecurityAuthentication(SecurityHttpClient http, ObjectMapper json, String integrationApiKey) {
        this.http = http;
        this.json = json;
        this.integrationApiKey = integrationApiKey;
    }

    public HttpHeaders headersFor(SecurityActor actor) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        if (actor == SecurityActor.ANONYMOUS) {
            return headers;
        }
        if (actor == SecurityActor.INTEGRATION) {
            headers.set("X-Integration-Api-Key", integrationApiKey);
            return headers;
        }

        SecurityRequest request = SecurityRequest.to(new SecurityScenario.Endpoint(POST, "/api/v1/auth/signin"))
                .jsonBody(actor.credentials()).build();
        ResponseEntity<byte[]> response = http.send(request, headers);
        if (response.getStatusCode().value() != 200) {
            throw new IllegalStateException("Вход " + actor + ": HTTP " + response.getStatusCode().value());
        }
        JsonNode token = json.readTree(response.getBody()).get("accessToken");
        if (token == null || !token.isTextual() || token.asText().isBlank()) {
            throw new IllegalStateException("Вход " + actor + ": сервер не вернул accessToken");
        }
        headers.setBearerAuth(token.asText());
        return headers;
    }
}
