package com.stockpilot.inventory.service;

import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.web.AdjustStockRequest;
import com.stockpilot.inventory.web.AdjustmentRequest;
import com.stockpilot.inventory.web.InitializeInventoryRequest;
import com.stockpilot.inventory.web.InitializeStockRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryStockServiceTest {

    @Mock
    private InventoryService inventoryService;

    private InventoryStockService service;

    @BeforeEach
    void setUp() {
        service = new InventoryStockService(inventoryService);
    }

    @Test
    void initializeDelegatesToInventoryService() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, Instant.now(), Instant.now());
        when(inventoryService.initialize(eq(productId), any(InitializeInventoryRequest.class))).thenReturn(balance);

        InventoryBalance result = service.initialize(new InitializeStockRequest(productId, 10));

        assertThat(result.getProductId()).isEqualTo(productId);
        assertThat(result.getQuantityOnHand()).isEqualTo(10);
        verify(inventoryService).initialize(eq(productId), any(InitializeInventoryRequest.class));
    }

    @Test
    void initializeMapsAlreadyInitialized() {
        UUID productId = UUID.randomUUID();
        when(inventoryService.initialize(eq(productId), any(InitializeInventoryRequest.class)))
                .thenThrow(new InventoryAlreadyInitializedException(productId.toString()));

        assertThatThrownBy(() -> service.initialize(new InitializeStockRequest(productId, 1)))
                .isInstanceOf(InventoryStockAlreadyExistsException.class);
    }

    @Test
    void getByProductIdMapsNotInitialized() {
        UUID productId = UUID.randomUUID();
        when(inventoryService.getBalance(productId)).thenThrow(new InventoryNotInitializedException(productId.toString()));

        assertThatThrownBy(() -> service.getByProductId(productId))
                .isInstanceOf(InventoryStockNotFoundException.class);
    }

    @Test
    void adjustDelegatesPositiveDeltaAsIncrease() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 8, Instant.now(), Instant.now());
        when(inventoryService.adjust(eq(productId), any(AdjustmentRequest.class))).thenReturn(balance);

        InventoryBalance result = service.adjust(productId, new AdjustStockRequest(3, "restock"));

        assertThat(result.getQuantityOnHand()).isEqualTo(8);
        verify(inventoryService).adjust(eq(productId), any(AdjustmentRequest.class));
    }

    @Test
    void adjustPropagatesProductNotFound() {
        UUID productId = UUID.randomUUID();
        when(inventoryService.adjust(eq(productId), any(AdjustmentRequest.class)))
                .thenThrow(new ProductNotFoundException(productId.toString()));

        assertThatThrownBy(() -> service.adjust(productId, new AdjustStockRequest(1, "x")))
                .isInstanceOf(ProductNotFoundException.class);
    }
}
