package gov.mib.aims.backend.controller.security.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.controller.security.model.SecurityRequest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.NoOpResponseErrorHandler;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

/** Настоящий HTTP: JSON и multipart формируют стандартные конвертеры Spring. */
public class SecurityHttpClient {
    private final URI baseUri;
    private final RestTemplate transport;
    private final SecurityHttpReport report;

    public SecurityHttpClient(String baseUrl, ObjectMapper json) {
        baseUri = URI.create(baseUrl);
        report = new SecurityHttpReport(json);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(10));
        transport = new RestTemplate(factory);
        // 401 и 403 — обычные результаты проверки доступа, а не транспортные ошибки.
        transport.setErrorHandler(new NoOpResponseErrorHandler());
        transport.getMessageConverters().removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
        transport.getMessageConverters().add(new MappingJackson2HttpMessageConverter(json));
        transport.getInterceptors().add((request, body, execution) -> {
            report.request(request, body);
            return execution.execute(request, body);
        });
    }

    public ResponseEntity<byte[]> send(SecurityRequest request, HttpHeaders authentication) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(authentication);
        if (request.contentType() != null) {
            headers.setContentType(request.contentType());
        }
        URI uri = baseUri.resolve(request.uri());
        ResponseEntity<byte[]> response = transport.exchange(uri, request.endpoint().method(),
                new HttpEntity<>(request.body(), headers), byte[].class);
        report.response(uri, response);
        return response;
    }
}
