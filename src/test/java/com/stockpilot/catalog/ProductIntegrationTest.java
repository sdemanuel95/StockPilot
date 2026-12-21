package com.stockpilot.catalog;

import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProductIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void createGetAndListProductsAgainstRealPostgres() {
        CreateProductRequest request = new CreateProductRequest("sku-100", "Steel Bolt", "M8 bolt", new BigDecimal("1.25"));

        ResponseEntity<ProductResponse> createResponse = restTemplate.postForEntity("/api/v1/products", request, ProductResponse.class);

        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createResponse.getHeaders().getLocation()).isNotNull();
        assertThat(createResponse.getBody()).isNotNull();
        assertThat(createResponse.getBody().sku()).isEqualTo("SKU-100");
        assertThat(createResponse.getBody().status()).isEqualTo(ProductStatus.ACTIVE);

        UUID id = createResponse.getBody().id();

        ResponseEntity<ProductResponse> getResponse = restTemplate.getForEntity("/api/v1/products/{id}", ProductResponse.class, id);
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResponse.getBody()).isNotNull();
        assertThat(getResponse.getBody().name()).isEqualTo("Steel Bolt");

        ResponseEntity<String> listResponse = restTemplate.getForEntity("/api/v1/products?size=10&page=0&sort=name,asc", String.class);
        assertThat(listResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResponse.getBody()).contains("SKU-100");
    }

    @Test
    void duplicateSkuReturnsConflict() {
        CreateProductRequest request = new CreateProductRequest("SKU-200", "Nut", null, new BigDecimal("0.50"));

        ResponseEntity<ProductResponse> first = restTemplate.postForEntity("/api/v1/products", request, ProductResponse.class);
        ResponseEntity<Map> second = restTemplate.postForEntity("/api/v1/products", request, Map.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody()).isNotNull();
        assertThat(second.getBody().get("code")).isEqualTo("DUPLICATE_SKU");
    }

    @Test
    void updateAndDeleteProduct() {
        CreateProductRequest create = new CreateProductRequest("SKU-300", "Washer", null, new BigDecimal("0.10"));
        ProductResponse created = restTemplate.postForEntity("/api/v1/products", create, ProductResponse.class).getBody();
        assertThat(created).isNotNull();

        Map<String, Object> updatePayload = Map.of(
                "sku", "SKU-300",
                "name", "Large Washer",
                "description", "Updated",
                "unitPrice", new BigDecimal("0.15"),
                "status", "INACTIVE"
        );

        ResponseEntity<ProductResponse> updateResponse = restTemplate.exchange(
                "/api/v1/products/{id}",
                HttpMethod.PUT,
                new HttpEntity<>(updatePayload),
                ProductResponse.class,
                created.id()
        );

        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updateResponse.getBody()).isNotNull();
        assertThat(updateResponse.getBody().name()).isEqualTo("Large Washer");
        assertThat(updateResponse.getBody().status()).isEqualTo(ProductStatus.INACTIVE);

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/api/v1/products/{id}",
                HttpMethod.DELETE,
                HttpEntity.EMPTY,
                Void.class,
                created.id()
        );
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<Map> getAfterDelete = restTemplate.getForEntity("/api/v1/products/{id}", Map.class, created.id());
        assertThat(getAfterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(getAfterDelete.getBody()).isNotNull();
        assertThat(getAfterDelete.getBody().get("code")).isEqualTo("PRODUCT_NOT_FOUND");
    }
}
