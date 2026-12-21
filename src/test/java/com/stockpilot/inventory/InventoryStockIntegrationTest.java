package com.stockpilot.inventory;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import com.stockpilot.inventory.web.AdjustStockRequest;
import com.stockpilot.inventory.web.InitializeStockRequest;
import com.stockpilot.inventory.web.InventoryStockResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryStockIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void initializeAdjustAndGetStock() {
        ProductResponse product = restTemplate.postForEntity(
                "/api/v1/products",
                new CreateProductRequest("SKU-INV-1", "Widget", null, new BigDecimal("9.99")),
                ProductResponse.class
        ).getBody();
        assertThat(product).isNotNull();

        ResponseEntity<InventoryStockResponse> init = restTemplate.postForEntity(
                "/api/v1/inventory/stocks",
                new InitializeStockRequest(product.id(), 10),
                InventoryStockResponse.class
        );

        assertThat(init.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(init.getBody()).isNotNull();
        assertThat(init.getBody().quantityOnHand()).isEqualTo(10);

        ResponseEntity<InventoryStockResponse> adjusted = restTemplate.postForEntity(
                "/api/v1/inventory/stocks/{productId}/adjustments",
                new AdjustStockRequest(-3, "sale"),
                InventoryStockResponse.class,
                product.id()
        );
        assertThat(adjusted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adjusted.getBody()).isNotNull();
        assertThat(adjusted.getBody().quantityOnHand()).isEqualTo(7);

        ResponseEntity<InventoryStockResponse> fetched = restTemplate.getForEntity(
                "/api/v1/inventory/stocks/{productId}", InventoryStockResponse.class, product.id());
        assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(fetched.getBody()).isNotNull();
        assertThat(fetched.getBody().quantityOnHand()).isEqualTo(7);
    }

    @Test
    void insufficientStockReturnsConflict() {
        ProductResponse product = restTemplate.postForEntity(
                "/api/v1/products",
                new CreateProductRequest("SKU-INV-2", "Gadget", null, new BigDecimal("5.00")),
                ProductResponse.class
        ).getBody();
        assertThat(product).isNotNull();

        restTemplate.postForEntity(
                "/api/v1/inventory/stocks",
                new InitializeStockRequest(product.id(), 2),
                InventoryStockResponse.class
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/stocks/{productId}/adjustments",
                new AdjustStockRequest(-5, "sale"),
                Map.class,
                product.id()
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("INSUFFICIENT_STOCK");
    }

    @Test
    void initializeUnknownProductReturnsNotFound() {
        UUID unknownProductId = UUID.randomUUID();
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/stocks",
                new InitializeStockRequest(unknownProductId, 1),
                Map.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("PRODUCT_NOT_FOUND");
    }
}
