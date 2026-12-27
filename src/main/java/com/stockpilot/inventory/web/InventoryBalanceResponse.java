package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.InventoryBalance;

import java.time.Instant;
import java.util.UUID;

public record InventoryBalanceResponse(
        UUID productId,
        long quantity,
        long reservedQuantity,
        long availableQuantity,
        Instant createdAt,
        Instant updatedAt
) {
    public static InventoryBalanceResponse from(InventoryBalance balance) {
        return new InventoryBalanceResponse(
                balance.getProductId(),
                balance.getQuantity(),
                balance.getReservedQuantity(),
                balance.getAvailableQuantity(),
                balance.getCreatedAt(),
                balance.getUpdatedAt()
        );
    }
}
