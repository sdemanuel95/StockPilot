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

class OpenApiIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @SuppressWarnings("unchecked")
    void apiDocsDescribeOperationsErrorContractAndIdempotencyHeader() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/v3/api-docs", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> doc = response.getBody();
        assertThat(doc).isNotNull();

        Map<String, Object> info = (Map<String, Object>) doc.get("info");
        assertThat(info.get("title")).isEqualTo("StockPilot API");
        assertThat(info.get("version")).isEqualTo("v1");

        Map<String, Object> paths = (Map<String, Object>) doc.get("paths");
        assertThat(paths.keySet()).contains(
                "/api/v1/products",
                "/api/v1/products/{id}/status",
                "/api/v1/inventory/products/{productId}/initialize",
                "/api/v1/inventory/products/{productId}/movements",
                "/api/v1/inventory/stocks",
                "/api/v1/customers",
                "/api/v1/orders",
                "/api/v1/orders/{id}/confirm",
                "/api/v1/health"
        );

        Map<String, Object> createOrder = (Map<String, Object>) ((Map<String, Object>) paths.get("/api/v1/orders")).get("post");
        List<Map<String, Object>> parameters = (List<Map<String, Object>>) createOrder.get("parameters");
        assertThat(parameters).anySatisfy(param -> {
            assertThat(param.get("name")).isEqualTo("Idempotency-Key");
            assertThat(param.get("in")).isEqualTo("header");
        });

        Map<String, Object> responses = (Map<String, Object>) createOrder.get("responses");
        for (String code : List.of("400", "404", "409")) {
            Map<String, Object> content = (Map<String, Object>) ((Map<String, Object>) responses.get(code)).get("content");
            Map<String, Object> schema = (Map<String, Object>) ((Map<String, Object>) content.get("application/json")).get("schema");
            assertThat(schema.get("$ref")).isEqualTo("#/components/schemas/ApiErrorResponse");
        }

        Map<String, Object> schemas = (Map<String, Object>) ((Map<String, Object>) doc.get("components")).get("schemas");
        Map<String, Object> errorSchema = (Map<String, Object>) schemas.get("ApiErrorResponse");
        assertThat(errorSchema).isNotNull();
        Map<String, Object> properties = (Map<String, Object>) errorSchema.get("properties");
        Map<String, Object> codeSchema = (Map<String, Object>) properties.get("code");
        assertThat((List<String>) codeSchema.get("enum")).contains("INSUFFICIENT_STOCK", "IDEMPOTENCY_KEY_CONFLICT", "DUPLICATE_SKU");

        List<Map<String, Object>> tags = (List<Map<String, Object>>) doc.get("tags");
        assertThat(tags).extracting("name").contains("Catalog", "Inventory", "Inventory (Legacy)", "Customers", "Orders", "System");
    }
}
