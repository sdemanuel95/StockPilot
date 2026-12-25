package com.stockpilot.catalog;

import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProductIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeEach
    void setUpRestTemplate() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
    }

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
    void updateChangesEditableFieldsAndKeepsSkuImmutable() {
        CreateProductRequest create = new CreateProductRequest("SKU-300", "Washer", null, new BigDecimal("0.10"));
        ProductResponse created = restTemplate.postForEntity("/api/v1/products", create, ProductResponse.class).getBody();
        assertThat(created).isNotNull();

        Map<String, Object> updatePayload = Map.of(
                "name", "Large Washer",
                "description", "Updated",
                "unitPrice", new BigDecimal("0.15")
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
        assertThat(updateResponse.getBody().sku()).isEqualTo("SKU-300");
        assertThat(updateResponse.getBody().name()).isEqualTo("Large Washer");
        assertThat(updateResponse.getBody().unitPrice()).isEqualByComparingTo("0.15");
        assertThat(updateResponse.getBody().status()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void changeStatusEndpointUpdatesStatus() {
        CreateProductRequest create = new CreateProductRequest("SKU-310", "Bracket", null, new BigDecimal("2.00"));
        ProductResponse created = restTemplate.postForEntity("/api/v1/products", create, ProductResponse.class).getBody();
        assertThat(created).isNotNull();

        ResponseEntity<ProductResponse> response = restTemplate.exchange(
                "/api/v1/products/{id}/status",
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("status", "INACTIVE")),
                ProductResponse.class,
                created.id()
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(ProductStatus.INACTIVE);
    }

    @Test
    void listSupportsFilters() {
        restTemplate.postForEntity("/api/v1/products", new CreateProductRequest("SKU-FLT-1", "Alpha Bolt", null, new BigDecimal("1.00")), ProductResponse.class);
        restTemplate.postForEntity("/api/v1/products", new CreateProductRequest("SKU-FLT-2", "Beta Nut", null, new BigDecimal("2.00")), ProductResponse.class);
        ProductResponse inactive = restTemplate.postForEntity("/api/v1/products", new CreateProductRequest("SKU-FLT-3", "Alpha Washer", null, new BigDecimal("3.00")), ProductResponse.class).getBody();
        assertThat(inactive).isNotNull();
        restTemplate.exchange("/api/v1/products/{id}/status", HttpMethod.PATCH, new HttpEntity<>(Map.of("status", "INACTIVE")), ProductResponse.class, inactive.id());

        ResponseEntity<String> byName = restTemplate.getForEntity("/api/v1/products?name=alpha", String.class);
        assertThat(byName.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(byName.getBody()).contains("Alpha Bolt");
        assertThat(byName.getBody()).contains("Alpha Washer");
        assertThat(byName.getBody()).doesNotContain("Beta Nut");

        ResponseEntity<String> bySku = restTemplate.getForEntity("/api/v1/products?sku=sku-flt-2", String.class);
        assertThat(bySku.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(bySku.getBody()).contains("SKU-FLT-2");
        assertThat(bySku.getBody()).doesNotContain("SKU-FLT-1");

        ResponseEntity<String> byStatus = restTemplate.getForEntity("/api/v1/products?status=INACTIVE&name=alpha", String.class);
        assertThat(byStatus.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(byStatus.getBody()).contains("SKU-FLT-3");
        assertThat(byStatus.getBody()).doesNotContain("SKU-FLT-1");
    }

    @Test
    void validationRejectsZeroPrice() {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/products",
                Map.of("sku", "SKU-ZERO", "name", "Bad", "unitPrice", 0),
                Map.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void unknownProductReturnsNotFound() {
        UUID unknownId = UUID.randomUUID();
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/v1/products/{id}", Map.class, unknownId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("PRODUCT_NOT_FOUND");
    }
}
