package com.stockpilot.inventory;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import com.stockpilot.customer.web.CreateCustomerRequest;
import com.stockpilot.customer.web.CustomerResponse;
import com.stockpilot.inventory.domain.MovementType;
import com.stockpilot.inventory.repository.InventoryBalanceRepository;
import com.stockpilot.inventory.repository.InventoryMovementRepository;
import com.stockpilot.inventory.web.InitializeInventoryRequest;
import com.stockpilot.order.web.CreateOrderItemRequest;
import com.stockpilot.order.web.CreateOrderRequest;
import com.stockpilot.order.web.OrderResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservationIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private InventoryBalanceRepository balanceRepository;

    @Autowired
    private InventoryMovementRepository movementRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void reservationLifecycleConsumesStockOnConfirm() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-A-" + suffix, "10.00").id();
        initializeInventory(productId, 100);
        UUID customerId = createCustomer("res-a-" + suffix + "@example.com");

        ResponseEntity<OrderResponse> created = restTemplate.postForEntity("/api/v1/orders",
                new CreateOrderRequest(customerId, List.of(new CreateOrderItemRequest(productId, 5))),
                OrderResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID orderId = created.getBody().id();
        assertBalance(productId, 100, 5, 95);

        List<?> reservation = movements(productId);
        assertThat(reservation).hasSize(2);
        Map<?, ?> reserve = (Map<?, ?>) reservation.get(0);
        assertThat(reserve.get("movementType")).isEqualTo("RESERVATION");
        assertThat(((Number) reserve.get("previousReserved")).longValue()).isEqualTo(0L);
        assertThat(((Number) reserve.get("newReserved")).longValue()).isEqualTo(5L);
        assertThat(((Number) reserve.get("previousBalance")).longValue()).isEqualTo(100L);
        assertThat(((Number) reserve.get("newBalance")).longValue()).isEqualTo(100L);
        assertThat(reserve.get("reference")).isEqualTo(orderId.toString());

        ResponseEntity<OrderResponse> confirmed = restTemplate.postForEntity(
                "/api/v1/orders/{id}/confirm", null, OrderResponse.class, orderId);
        assertThat(confirmed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertBalance(productId, 95, 0, 95);

        reservation = movements(productId);
        assertThat(reservation).hasSize(3);
        Map<?, ?> consume = (Map<?, ?>) reservation.get(0);
        assertThat(consume.get("movementType")).isEqualTo("RESERVATION_CONSUME");
        assertThat(((Number) consume.get("previousBalance")).longValue()).isEqualTo(100L);
        assertThat(((Number) consume.get("newBalance")).longValue()).isEqualTo(95L);
        assertThat(((Number) consume.get("previousReserved")).longValue()).isEqualTo(5L);
        assertThat(((Number) consume.get("newReserved")).longValue()).isEqualTo(0L);

        ResponseEntity<OrderResponse> cancelled = restTemplate.postForEntity(
                "/api/v1/orders/{id}/cancel", null, OrderResponse.class, orderId);
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertBalance(productId, 95, 0, 95);
        assertThat(movements(productId)).hasSize(3);
    }

    @Test
    void cancelCreatedOrderReleasesReservation() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-B-" + suffix, "10.00").id();
        initializeInventory(productId, 20);
        UUID customerId = createCustomer("res-b-" + suffix + "@example.com");

        ResponseEntity<OrderResponse> created = restTemplate.postForEntity("/api/v1/orders",
                new CreateOrderRequest(customerId, List.of(new CreateOrderItemRequest(productId, 7))),
                OrderResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertBalance(productId, 20, 7, 13);

        ResponseEntity<OrderResponse> cancelled = restTemplate.postForEntity(
                "/api/v1/orders/{id}/cancel", null, OrderResponse.class, created.getBody().id());
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertBalance(productId, 20, 0, 20);

        List<?> history = movements(productId);
        assertThat(history).hasSize(3);
        Map<?, ?> release = (Map<?, ?>) history.get(0);
        assertThat(release.get("movementType")).isEqualTo("RESERVATION_RELEASE");
        assertThat(((Number) release.get("previousReserved")).longValue()).isEqualTo(7L);
        assertThat(((Number) release.get("newReserved")).longValue()).isEqualTo(0L);
        assertThat(((Number) release.get("previousBalance")).longValue()).isEqualTo(20L);
        assertThat(((Number) release.get("newBalance")).longValue()).isEqualTo(20L);
    }

    @Test
    void idempotentCreateReservesOnce() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-C-" + suffix, "10.00").id();
        initializeInventory(productId, 20);
        UUID customerId = createCustomer("res-c-" + suffix + "@example.com");
        String key = "order-" + suffix;

        HttpHeaders headers = new HttpHeaders();
        headers.set("Idempotency-Key", key);
        HttpEntity<CreateOrderRequest> entity = new HttpEntity<>(
                new CreateOrderRequest(customerId, List.of(new CreateOrderItemRequest(productId, 3))), headers);

        ResponseEntity<OrderResponse> first = restTemplate.postForEntity("/api/v1/orders", entity, OrderResponse.class);
        ResponseEntity<OrderResponse> replay = restTemplate.postForEntity("/api/v1/orders", entity, OrderResponse.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(replay.getBody().id()).isEqualTo(first.getBody().id());
        assertBalance(productId, 20, 3, 17);
        assertThat(movements(productId)).hasSize(2);
    }

    @Test
    void manualAdjustmentCannotConsumeReservedStock() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-D-" + suffix, "10.00").id();
        initializeInventory(productId, 10);
        UUID customerId = createCustomer("res-d-" + suffix + "@example.com");

        restTemplate.postForEntity("/api/v1/orders",
                new CreateOrderRequest(customerId, List.of(new CreateOrderItemRequest(productId, 8))),
                OrderResponse.class);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/adjustments",
                Map.of("type", "DECREASE", "quantity", 5, "reason", "damage"),
                Map.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().get("code")).isEqualTo("INSUFFICIENT_STOCK");
        assertBalance(productId, 10, 8, 2);
        assertThat(movements(productId)).hasSize(2);
    }

    @Test
    void concurrentOrderCreationsNeverOversell() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-E-" + suffix, "10.00").id();
        initializeInventory(productId, 50);
        UUID customerId = createCustomer("res-e-" + suffix + "@example.com");

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            int index = i;
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await(10, TimeUnit.SECONDS);
                    HttpHeaders headers = new HttpHeaders();
                    headers.set("Idempotency-Key", "race-" + suffix + "-" + index);
                    HttpEntity<CreateOrderRequest> entity = new HttpEntity<>(
                            new CreateOrderRequest(customerId, List.of(new CreateOrderItemRequest(productId, 10))), headers);
                    ResponseEntity<String> response = restTemplate.postForEntity("/api/v1/orders", entity, String.class);
                    if (response.getStatusCode() == HttpStatus.CREATED) {
                        created.incrementAndGet();
                    } else if (response.getStatusCode() == HttpStatus.CONFLICT) {
                        rejected.incrementAndGet();
                    }
                } catch (Exception ignored) {
                    // asserted via final state below
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(created.get()).isEqualTo(5);
        assertThat(rejected.get()).isEqualTo(5);
        assertBalance(productId, 50, 50, 0);
        // 1 initialization + 5 reservations
        assertThat(movementRepository.findByProductId(productId, PageRequest.of(0, 50)).getTotalElements()).isEqualTo(6);
        assertThat(movementRepository.findByProductId(productId, PageRequest.of(0, 50)).getContent())
                .allMatch(m -> m.getMovementType() == MovementType.INITIALIZATION
                        || (m.getMovementType() == MovementType.RESERVATION
                            && m.getNewReserved() == m.getPreviousReserved() + m.getQuantity()
                            && m.getNewReserved() <= m.getNewBalance()));
    }

    @Test
    void databaseConstraintRejectsReservationsAbovePhysicalQuantity() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID productId = createProduct("SKU-RES-F-" + suffix, "10.00").id();
        initializeInventory(productId, 10);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE inventory_balance SET reserved_quantity = 11 WHERE product_id = ?", productId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertBalance(productId, 10, 0, 10);
    }

    private void assertBalance(UUID productId, long quantity, long reserved, long available) {
        var balance = balanceRepository.findByProductId(productId).orElseThrow();
        assertThat(balance.getQuantity()).isEqualTo(quantity);
        assertThat(balance.getReservedQuantity()).isEqualTo(reserved);
        assertThat(balance.getAvailableQuantity()).isEqualTo(available);
    }

    private List<?> movements(UUID productId) {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                "/api/v1/inventory/products/{productId}/movements?page=0&size=50", Map.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (List<?>) response.getBody().get("content");
    }

    private ProductResponse createProduct(String sku, String price) {
        ResponseEntity<ProductResponse> response = restTemplate.postForEntity(
                "/api/v1/products",
                new CreateProductRequest(sku, "Test Product", null, new BigDecimal(price)),
                ProductResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private void initializeInventory(UUID productId, long quantity) {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/initialize",
                new InitializeInventoryRequest(quantity, "Test init"),
                Map.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private UUID createCustomer(String email) {
        ResponseEntity<CustomerResponse> response = restTemplate.postForEntity(
                "/api/v1/customers",
                new CreateCustomerRequest("Test Buyer", email, null),
                CustomerResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().id();
    }
}
