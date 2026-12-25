package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.InventoryBalance;

import java.time.Instant;
import java.util.UUID;

public record InventoryStockResponse(
        UUID id,
        UUID productId,
        int quantityOnHand,
        Instant createdAt,
        Instant updatedAt
) {
    public static InventoryStockResponse from(InventoryBalance balance) {
        return new InventoryStockResponse(
                balance.getId(),
                balance.getProductId(),
                balance.getQuantityOnHand(),
                balance.getCreatedAt(),
                balance.getUpdatedAt()
        );
    }
}
