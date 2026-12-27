package com.stockpilot.infrastructure.web;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ObservabilityIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @SuppressWarnings("unchecked")
    void healthEndpointEchoesRequestId() {
        var headers = new org.springframework.http.HttpHeaders();
        headers.set(RequestLoggingFilter.REQUEST_ID_HEADER, "obs-trace-123");
        ResponseEntity<Map> response = restTemplate.exchange(
                "/api/v1/health", org.springframework.http.HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(headers), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst(RequestLoggingFilter.REQUEST_ID_HEADER)).isEqualTo("obs-trace-123");
    }

    @Test
    @SuppressWarnings("unchecked")
    void actuatorHealthInfoAndRequestMetricsAreAvailable() {
        ResponseEntity<Map> health = restTemplate.getForEntity("/actuator/health", Map.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).containsEntry("status", "UP");

        ResponseEntity<Map> info = restTemplate.getForEntity("/actuator/info", Map.class);
        assertThat(info.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> app = (Map<String, Object>) info.getBody().get("app");
        assertThat(app).containsEntry("name", "StockPilot");

        ResponseEntity<Map> metrics = restTemplate.getForEntity("/actuator/metrics/http.server.requests", Map.class);
        assertThat(metrics.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = metrics.getBody();
        assertThat(body.get("name")).isEqualTo("http.server.requests");
        List<Map<String, Object>> availableTags = (List<Map<String, Object>>) body.get("availableTags");
        assertThat(availableTags).anySatisfy(tag -> {
            assertThat(tag.get("tag")).isEqualTo("application");
            assertThat((List<String>) tag.get("values")).contains("stockpilot");
        });
    }
}
