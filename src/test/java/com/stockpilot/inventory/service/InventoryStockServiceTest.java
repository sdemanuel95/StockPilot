package com.stockpilot.inventory.service;

import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.inventory.domain.InventoryStock;
import com.stockpilot.inventory.repository.InventoryStockRepository;
import com.stockpilot.inventory.web.AdjustStockRequest;
import com.stockpilot.inventory.web.InitializeStockRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryStockServiceTest {

    @Mock
    private InventoryStockRepository inventoryStockRepository;

    @Mock
    private ProductRepository productRepository;

    private InventoryStockService service;

    @BeforeEach
    void setUp() {
        service = new InventoryStockService(inventoryStockRepository, productRepository);
    }

    @Test
    void initializeCreatesStockForExistingProduct() {
        UUID productId = UUID.randomUUID();
        InitializeStockRequest request = new InitializeStockRequest(productId, 10);
        when(productRepository.existsById(productId)).thenReturn(true);
        when(inventoryStockRepository.existsByProductId(productId)).thenReturn(false);
        when(inventoryStockRepository.save(any(InventoryStock.class))).thenAnswer(inv -> inv.getArgument(0));

        InventoryStock result = service.initialize(request);

        assertThat(result.getProductId()).isEqualTo(productId);
        assertThat(result.getQuantityOnHand()).isEqualTo(10);
        verify(inventoryStockRepository).save(any(InventoryStock.class));
    }

    @Test
    void initializeRejectsUnknownProduct() {
        UUID productId = UUID.randomUUID();
        when(productRepository.existsById(productId)).thenReturn(false);

        assertThatThrownBy(() -> service.initialize(new InitializeStockRequest(productId, 0)))
                .isInstanceOf(ProductNotFoundException.class);

        verify(inventoryStockRepository, never()).save(any());
    }

    @Test
    void adjustRejectsNegativeResult() {
        UUID productId = UUID.randomUUID();
        InventoryStock stock = new InventoryStock(UUID.randomUUID(), productId, 2, Instant.now(), Instant.now());
        when(inventoryStockRepository.findByProductId(productId)).thenReturn(Optional.of(stock));

        assertThatThrownBy(() -> service.adjust(productId, new AdjustStockRequest(-3, "sale")))
                .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void adjustUpdatesQuantity() {
        UUID productId = UUID.randomUUID();
        InventoryStock stock = new InventoryStock(UUID.randomUUID(), productId, 5, Instant.now(), Instant.now());
        when(inventoryStockRepository.findByProductId(productId)).thenReturn(Optional.of(stock));
        when(inventoryStockRepository.save(any(InventoryStock.class))).thenAnswer(inv -> inv.getArgument(0));

        InventoryStock result = service.adjust(productId, new AdjustStockRequest(3, "restock"));

        assertThat(result.getQuantityOnHand()).isEqualTo(8);
    }
}
