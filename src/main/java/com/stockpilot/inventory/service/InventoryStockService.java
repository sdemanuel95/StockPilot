package com.stockpilot.inventory.service;

import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.web.AdjustStockRequest;
import com.stockpilot.inventory.web.AdjustmentRequest;
import com.stockpilot.inventory.web.InitializeInventoryRequest;
import com.stockpilot.inventory.web.InitializeStockRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Legacy compatibility service kept for existing /api/v1/inventory/stocks endpoints.
 * Delegates to InventoryService so balance and movement history remain the source of truth.
 */
@Service
public class InventoryStockService {

    private final InventoryService inventoryService;

    public InventoryStockService(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Transactional
    public InventoryBalance initialize(InitializeStockRequest request) {
        try {
            return inventoryService.initialize(request.productId(),
                    new InitializeInventoryRequest((long) request.initialQuantity(), "Legacy stock initialization"));
        } catch (InventoryAlreadyInitializedException ex) {
            throw new InventoryStockAlreadyExistsException(request.productId().toString());
        }
    }

    @Transactional(readOnly = true)
    public InventoryBalance getByProductId(UUID productId) {
        try {
            return inventoryService.getBalance(productId);
        } catch (InventoryNotInitializedException ex) {
            throw new InventoryStockNotFoundException(productId.toString());
        }
    }

    @Transactional
    public InventoryBalance adjust(UUID productId, AdjustStockRequest request) {
        int delta = request.delta();
        if (delta == 0) {
            return getByProductId(productId);
        }
        AdjustmentRequest.AdjustmentType type = delta > 0
                ? AdjustmentRequest.AdjustmentType.INCREASE
                : AdjustmentRequest.AdjustmentType.DECREASE;
        long qty = Math.abs((long) delta);
        try {
            return inventoryService.adjust(productId, new AdjustmentRequest(type, qty, request.reason()));
        } catch (InventoryNotInitializedException ex) {
            throw new InventoryStockNotFoundException(productId.toString());
        }
    }
}
