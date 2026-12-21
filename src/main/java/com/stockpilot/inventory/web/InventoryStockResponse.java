package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.InventoryStock;

import java.time.Instant;
import java.util.UUID;

public record InventoryStockResponse(
        UUID id,
        UUID productId,
        int quantityOnHand,
        Instant createdAt,
        Instant updatedAt
) {
    public static InventoryStockResponse from(InventoryStock stock) {
        return new InventoryStockResponse(
                stock.getId(),
                stock.getProductId(),
                stock.getQuantityOnHand(),
                stock.getCreatedAt(),
                stock.getUpdatedAt()
        );
    }
}
