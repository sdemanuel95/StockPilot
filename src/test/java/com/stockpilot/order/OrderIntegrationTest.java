package com.stockpilot.order;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import com.stockpilot.customer.web.CreateCustomerRequest;
import com.stockpilot.customer.web.CustomerResponse;
import com.stockpilot.inventory.web.InitializeStockRequest;
import com.stockpilot.inventory.web.InventoryStockResponse;
import com.stockpilot.order.domain.OrderStatus;
import com.stockpilot.order.web.CreateOrderItemRequest;
import com.stockpilot.order.web.CreateOrderRequest;
import com.stockpilot.order.web.OrderResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void createConfirmAndCancelOrder() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ProductResponse product = createProduct("SKU-ORD-" + suffix, "10.00");
        initializeStock(product.id(), 20);
        CustomerResponse customer = createCustomer("buyer-" + suffix + "@example.com");

        CreateOrderRequest request = new CreateOrderRequest(customer.id(),
                List.of(new CreateOrderItemRequest(product.id(), 3)));
        ResponseEntity<OrderResponse> created = restTemplate.postForEntity("/api/v1/orders", request, OrderResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        assertThat(created.getBody().status()).isEqualTo(OrderStatus.CREATED);
        assertThat(created.getBody().totalAmount()).isEqualByComparingTo("30.00");
        assertThat(created.getBody().items()).hasSize(1);
        assertThat(created.getBody().items().get(0).productSku()).isEqualTo("SKU-ORD-" + suffix.toUpperCase());

        UUID orderId = created.getBody().id();
        ResponseEntity<OrderResponse> confirmed = restTemplate.postForEntity(
                "/api/v1/orders/{id}/confirm", null, OrderResponse.class, orderId);
        assertThat(confirmed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(confirmed.getBody()).isNotNull();
        assertThat(confirmed.getBody().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(getStock(product.id()).quantityOnHand()).isEqualTo(17);

        ResponseEntity<OrderResponse> cancelled = restTemplate.postForEntity(
                "/api/v1/orders/{id}/cancel", null, OrderResponse.class, orderId);
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cancelled.getBody()).isNotNull();
        assertThat(cancelled.getBody().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(getStock(product.id()).quantityOnHand()).isEqualTo(20);
    }

    @Test
    void confirmWithInsufficientStockDoesNotChangeAnyInventory() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ProductResponse first = createProduct("SKU-ORD-A-" + suffix, "10.00");
        ProductResponse second = createProduct("SKU-ORD-B-" + suffix, "5.00");
        initializeStock(first.id(), 10);
        initializeStock(second.id(), 1);
        CustomerResponse customer = createCustomer("buyer2-" + suffix + "@example.com");

        CreateOrderRequest request = new CreateOrderRequest(customer.id(), List.of(
                new CreateOrderItemRequest(first.id(), 2),
                new CreateOrderItemRequest(second.id(), 5)
        ));
        ResponseEntity<OrderResponse> created = restTemplate.postForEntity("/api/v1/orders", request, OrderResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/orders/{id}/confirm", null, Map.class, created.getBody().id());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(getStock(first.id()).quantityOnHand()).isEqualTo(10);
        assertThat(getStock(second.id()).quantityOnHand()).isEqualTo(1);
    }

    @Test
    void confirmAlreadyConfirmedOrderReturnsInvalidState() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ProductResponse product = createProduct("SKU-ORD-C-" + suffix, "2.00");
        initializeStock(product.id(), 5);
        CustomerResponse customer = createCustomer("buyer3-" + suffix + "@example.com");

        ResponseEntity<OrderResponse> created = restTemplate.postForEntity(
                "/api/v1/orders",
                new CreateOrderRequest(customer.id(), List.of(new CreateOrderItemRequest(product.id(), 1))),
                OrderResponse.class
        );
        UUID orderId = created.getBody().id();
        assertThat(restTemplate.postForEntity("/api/v1/orders/{id}/confirm", null, OrderResponse.class, orderId)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/orders/{id}/confirm", null, Map.class, orderId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("INVALID_ORDER_STATE");
    }

    @Test
    void createOrderForInactiveCustomerReturnsConflict() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        CustomerResponse customer = createCustomer("buyer4-" + suffix + "@example.com");
        Map<String, Object> update = Map.of(
                "name", customer.name(),
                "email", customer.email(),
                "phone", "",
                "status", "INACTIVE"
        );
        ResponseEntity<CustomerResponse> deactivated = restTemplate.exchange(
                "/api/v1/customers/{id}", HttpMethod.PUT, new HttpEntity<>(update), CustomerResponse.class, customer.id());
        assertThat(deactivated.getStatusCode()).isEqualTo(HttpStatus.OK);

        CreateOrderRequest request = new CreateOrderRequest(customer.id(),
                List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1)));
        ResponseEntity<Map> response = restTemplate.postForEntity("/api/v1/orders", request, Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("code")).isEqualTo("CUSTOMER_NOT_ACTIVE");
    }

    private ProductResponse createProduct(String sku, String price) {
        ResponseEntity<ProductResponse> response = restTemplate.postForEntity(
                "/api/v1/products",
                new CreateProductRequest(sku, "Test Product", null, new BigDecimal(price)),
                ProductResponse.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private void initializeStock(UUID productId, int quantity) {
        ResponseEntity<InventoryStockResponse> response = restTemplate.postForEntity(
                "/api/v1/inventory/stocks",
                new InitializeStockRequest(productId, quantity),
                InventoryStockResponse.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private InventoryStockResponse getStock(UUID productId) {
        ResponseEntity<InventoryStockResponse> response = restTemplate.getForEntity(
                "/api/v1/inventory/stocks/{productId}", InventoryStockResponse.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private CustomerResponse createCustomer(String email) {
        ResponseEntity<CustomerResponse> response = restTemplate.postForEntity(
                "/api/v1/customers",
                new CreateCustomerRequest("Test Buyer", email, null),
                CustomerResponse.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }
}
