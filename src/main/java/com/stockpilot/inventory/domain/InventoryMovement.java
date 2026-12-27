package com.stockpilot.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_movement")
public class InventoryMovement {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, updatable = false, length = 30)
    private MovementType movementType;

    @Column(name = "quantity", nullable = false, updatable = false)
    private long quantity;

    @Column(name = "previous_balance", nullable = false, updatable = false)
    private long previousBalance;

    @Column(name = "new_balance", nullable = false, updatable = false)
    private long newBalance;

    @Column(name = "previous_reserved", nullable = false, updatable = false)
    private long previousReserved;

    @Column(name = "new_reserved", nullable = false, updatable = false)
    private long newReserved;

    @Column(name = "reason", updatable = false, length = 500)
    private String reason;

    @Column(name = "reference", updatable = false, length = 100)
    private String reference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InventoryMovement() {
    }

    private InventoryMovement(UUID id, UUID productId, MovementType movementType, long quantity,
                              long previousBalance, long newBalance, long previousReserved, long newReserved,
                              String reason, String reference, Instant createdAt) {
        this.id = id;
        this.productId = productId;
        this.movementType = movementType;
        this.quantity = quantity;
        this.previousBalance = previousBalance;
        this.newBalance = newBalance;
        this.previousReserved = previousReserved;
        this.newReserved = newReserved;
        this.reason = reason;
        this.reference = reference;
        this.createdAt = createdAt;
    }

    public static InventoryMovement of(UUID productId, MovementType movementType, long quantity,
                                       long previousBalance, long newBalance, String reason, String reference) {
        return of(productId, movementType, quantity, previousBalance, newBalance, 0L, 0L, reason, reference);
    }

    public static InventoryMovement of(UUID productId, MovementType movementType, long quantity,
                                       long previousBalance, long newBalance, long previousReserved, long newReserved,
                                       String reason, String reference) {
        return new InventoryMovement(UUID.randomUUID(), productId, movementType, quantity,
                previousBalance, newBalance, previousReserved, newReserved,
                normalize(reason), normalize(reference), Instant.now());
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public MovementType getMovementType() { return movementType; }
    public long getQuantity() { return quantity; }
    public long getPreviousBalance() { return previousBalance; }
    public long getNewBalance() { return newBalance; }
    public long getPreviousReserved() { return previousReserved; }
    public long getNewReserved() { return newReserved; }
    public String getReason() { return reason; }
    public String getReference() { return reference; }
    public Instant getCreatedAt() { return createdAt; }
}
