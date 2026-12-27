package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.InventoryMovement;
import com.stockpilot.inventory.domain.MovementType;

import java.time.Instant;
import java.util.UUID;

public record InventoryMovementResponse(
        UUID id,
        UUID productId,
        MovementType movementType,
        long quantity,
        long previousBalance,
        long newBalance,
        long previousReserved,
        long newReserved,
        String reason,
        String reference,
        Instant createdAt
) {
    public static InventoryMovementResponse from(InventoryMovement movement) {
        return new InventoryMovementResponse(
                movement.getId(),
                movement.getProductId(),
                movement.getMovementType(),
                movement.getQuantity(),
                movement.getPreviousBalance(),
                movement.getNewBalance(),
                movement.getPreviousReserved(),
                movement.getNewReserved(),
                movement.getReason(),
                movement.getReference(),
                movement.getCreatedAt()
        );
    }
}
