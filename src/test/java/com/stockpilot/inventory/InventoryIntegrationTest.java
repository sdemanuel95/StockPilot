package com.stockpilot.inventory;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.ProductResponse;
import com.stockpilot.inventory.domain.MovementType;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryService;
import com.stockpilot.inventory.web.AdjustmentRequest;
import com.stockpilot.inventory.web.InitializeInventoryRequest;
import com.stockpilot.inventory.web.ReceiptRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private com.stockpilot.inventory.repository.InventoryBalanceRepository balanceRepository;

    @Autowired
    private com.stockpilot.inventory.repository.InventoryMovementRepository movementRepository;

    @Test
    void initializeReceiptAdjustmentAndMovementHistory() {
        UUID productId = createProduct("SKU-INV-A1", "10.00").id();

        ResponseEntity<Map> init = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/initialize",
                new InitializeInventoryRequest(100L, "Initial warehouse inventory"),
                Map.class,
                productId);
        assertThat(init.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(init.getBody()).isNotNull();
        assertThat(((Number) init.getBody().get("quantity")).longValue()).isEqualTo(100L);

        ResponseEntity<Map> receipt = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/receipts",
                new ReceiptRequest(50L, "PURCHASE-2026-001", "Supplier delivery"),
                Map.class,
                productId);
        assertThat(receipt.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(((Number) receipt.getBody().get("quantity")).longValue()).isEqualTo(150L);

        ResponseEntity<Map> adjust = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/adjustments",
                new AdjustmentRequest(AdjustmentRequest.AdjustmentType.DECREASE, 5L, "Damaged products"),
                Map.class,
                productId);
        assertThat(adjust.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(((Number) adjust.getBody().get("quantity")).longValue()).isEqualTo(145L);

        ResponseEntity<Map> balance = restTemplate.getForEntity("/api/v1/inventory/products/{productId}", Map.class, productId);
        assertThat(balance.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) balance.getBody().get("quantity")).longValue()).isEqualTo(145L);

        ResponseEntity<Map> movements = restTemplate.getForEntity(
                "/api/v1/inventory/products/{productId}/movements?page=0&size=10", Map.class, productId);
        assertThat(movements.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(movements.getBody()).isNotNull();
        assertThat(((Number) ((Map<?, ?>) movements.getBody().get("page")).get("totalElements")).intValue()).isEqualTo(3);
        // newest first
        java.util.List<?> content = (java.util.List<?>) movements.getBody().get("content");
        Map<?, ?> first = (Map<?, ?>) content.get(0);
        assertThat(first.get("movementType")).isEqualTo("ADJUSTMENT_DECREASE");
        assertThat(((Number) first.get("previousBalance")).longValue()).isEqualTo(150L);
        assertThat(((Number) first.get("newBalance")).longValue()).isEqualTo(145L);
    }

    @Test
    void duplicateInitializationReturnsConflict() {
        UUID productId = createProduct("SKU-INV-A2", "5.00").id();
        InitializeInventoryRequest request = new InitializeInventoryRequest(10L, "init");
        ResponseEntity<Map> first = restTemplate.postForEntity("/api/v1/inventory/products/{productId}/initialize", request, Map.class, productId);
        ResponseEntity<Map> second = restTemplate.postForEntity("/api/v1/inventory/products/{productId}/initialize", request, Map.class, productId);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody().get("code")).isEqualTo("INVENTORY_ALREADY_INITIALIZED");
    }

    @Test
    void insufficientDecreaseReturnsConflictAndKeepsBalance() {
        UUID productId = createProduct("SKU-INV-A3", "5.00").id();
        restTemplate.postForEntity("/api/v1/inventory/products/{productId}/initialize", new InitializeInventoryRequest(2L, null), Map.class, productId);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/adjustments",
                new AdjustmentRequest(AdjustmentRequest.AdjustmentType.DECREASE, 5L, "too much"),
                Map.class,
                productId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().get("code")).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(balanceRepository.findByProductId(productId).orElseThrow().getQuantity()).isEqualTo(2L);
        assertThat(movementRepository.findByProductId(productId, org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
    }

    @Test
    void missingProductReturnsNotFound() {
        UUID unknown = UUID.randomUUID();
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/initialize",
                new InitializeInventoryRequest(1L, null), Map.class, unknown);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().get("code")).isEqualTo("PRODUCT_NOT_FOUND");
    }

    @Test
    void movementsForUninitializedInventoryReturnsNotInitialized() {
        UUID productId = createProduct("SKU-INV-A4", "5.00").id();
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/v1/inventory/products/{productId}/movements", Map.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().get("code")).isEqualTo("INVENTORY_NOT_INITIALIZED");
    }

    @Test
    void receiptReferenceTooLongRollsBackAtomically() {
        UUID productId = createProduct("SKU-INV-A5", "5.00").id();
        inventoryService.initialize(productId, new InitializeInventoryRequest(10L, "init"));

        String tooLongReference = "R".repeat(101);
        assertThatThrownBy(() -> inventoryService.receive(productId, new ReceiptRequest(5L, tooLongReference, "bad ref")))
                .isInstanceOf(Exception.class);

        // balance must remain unchanged and no extra movement recorded
        assertThat(balanceRepository.findByProductId(productId).orElseThrow().getQuantity()).isEqualTo(10L);
        assertThat(movementRepository.findByProductId(productId, org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
    }

    @Test
    void concurrentDecreasesDoNotLoseUpdatesOrGoNegative() throws Exception {
        UUID productId = createProduct("SKU-INV-A6", "5.00").id();
        inventoryService.initialize(productId, new InitializeInventoryRequest(100L, "init"));

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await(10, TimeUnit.SECONDS);
                    inventoryService.adjust(productId, new AdjustmentRequest(AdjustmentRequest.AdjustmentType.DECREASE, 10L, "concurrent"));
                    successes.incrementAndGet();
                } catch (InsufficientStockException ex) {
                    insufficient.incrementAndGet();
                } catch (Exception ignored) {
                    // no-op; asserted below via final state
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        long finalQty = balanceRepository.findByProductId(productId).orElseThrow().getQuantity();
        long movementCount = movementRepository.findByProductId(productId, org.springframework.data.domain.PageRequest.of(0, 50)).getTotalElements();

        assertThat(successes.get()).isEqualTo(10);
        assertThat(insufficient.get()).isEqualTo(0);
        assertThat(finalQty).isEqualTo(0L);
        // 1 initialization + 10 decreases
        assertThat(movementCount).isEqualTo(11);
        // verify movement balances are consistent
        var movements = movementRepository.findByProductId(productId, org.springframework.data.domain.PageRequest.of(0, 50, org.springframework.data.domain.Sort.by("createdAt").descending()));
        assertThat(movements.getContent()).allMatch(m -> m.getNewBalance() == m.getPreviousBalance() - m.getQuantity() || m.getMovementType() == MovementType.INITIALIZATION);
    }

    @Test
    void invalidQuantityAndMissingReasonReturnValidationError() {
        UUID productId = createProduct("SKU-INV-A7", "5.00").id();
        ResponseEntity<Map> badInit = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/initialize",
                Map.of("initialQuantity", 0),
                Map.class, productId);
        assertThat(badInit.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badInit.getBody().get("code")).isEqualTo("VALIDATION_ERROR");

        restTemplate.postForEntity("/api/v1/inventory/products/{productId}/initialize", new InitializeInventoryRequest(10L, "init"), Map.class, productId);
        ResponseEntity<Map> badAdjust = restTemplate.postForEntity(
                "/api/v1/inventory/products/{productId}/adjustments",
                Map.of("type", "DECREASE", "quantity", 1),
                Map.class, productId);
        assertThat(badAdjust.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badAdjust.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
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
}
