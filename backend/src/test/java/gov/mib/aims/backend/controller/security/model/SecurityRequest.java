package gov.mib.aims.backend.controller.security.model;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

public record SecurityRequest(SecurityScenario.Endpoint endpoint, URI uri, Object body, MediaType contentType) {

    public static Builder to(SecurityScenario.Endpoint endpoint) {
        return new Builder(endpoint);
    }

    public static class Builder {
        private final SecurityScenario.Endpoint endpoint;
        private final Map<String, Object> pathParameters = new LinkedHashMap<>();
        private final MultiValueMap<String, String> queryParameters = new LinkedMultiValueMap<>();
        private Object body;
        private MediaType contentType;

        private Builder(SecurityScenario.Endpoint endpoint) {
            this.endpoint = endpoint;
        }

        public Builder pathParam(String name, Object value) {
            pathParameters.put(name, value);
            return this;
        }

        public Builder jsonBody(Object value) {
            setBody(value, MediaType.APPLICATION_JSON);
            return this;
        }

        public Builder queryParam(String name, Object value) {
            queryParameters.add(name, value.toString());
            return this;
        }

        public Builder file(String partName, Resource file) {
            MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
            parts.add(partName, file);
            setBody(parts, MediaType.MULTIPART_FORM_DATA);
            return this;
        }

        private void setBody(Object value, MediaType type) {
            if (contentType != null) {
                throw new IllegalStateException("Тело запроса уже задано: " + endpoint);
            }
            body = value;
            contentType = type;
        }

        public SecurityRequest build() {
            URI uri = UriComponentsBuilder.fromPath(endpoint.path())
                    .queryParams(queryParameters)
                    .buildAndExpand(pathParameters).encode().toUri();
            return new SecurityRequest(endpoint, uri, body, contentType);
        }
    }
}
