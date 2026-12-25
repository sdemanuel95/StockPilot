package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.InventoryBalance;

import java.time.Instant;
import java.util.UUID;

public record InventoryBalanceResponse(
        UUID productId,
        long quantity,
        Instant createdAt,
        Instant updatedAt
) {
    public static InventoryBalanceResponse from(InventoryBalance balance) {
        return new InventoryBalanceResponse(
                balance.getProductId(),
                balance.getQuantity(),
                balance.getCreatedAt(),
                balance.getUpdatedAt()
        );
    }
}
