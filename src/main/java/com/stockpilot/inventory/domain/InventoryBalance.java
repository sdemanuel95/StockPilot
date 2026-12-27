package com.stockpilot.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_balance")
public class InventoryBalance {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "product_id", nullable = false, updatable = false, unique = true)
    private UUID productId;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    @Column(name = "reserved_quantity", nullable = false)
    private long reservedQuantity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected InventoryBalance() {
    }

    public InventoryBalance(UUID id, UUID productId, long quantity, Instant createdAt, Instant updatedAt) {
        this(id, productId, quantity, 0L, createdAt, updatedAt);
    }

    public InventoryBalance(UUID id, UUID productId, long quantity, long reservedQuantity,
                            Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.productId = productId;
        this.quantity = quantity;
        this.reservedQuantity = reservedQuantity;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static InventoryBalance initialize(UUID productId, long initialQuantity) {
        Instant now = Instant.now();
        return new InventoryBalance(UUID.randomUUID(), productId, initialQuantity, 0L, now, now);
    }

    public long getAvailableQuantity() {
        return quantity - reservedQuantity;
    }

    public void increase(long amount) {
        this.quantity = this.quantity + amount;
        this.updatedAt = Instant.now();
    }

    public void decrease(long amount) {
        long next = this.quantity - amount;
        if (next < 0) {
            throw new IllegalArgumentException("resulting quantity must not be negative");
        }
        this.quantity = next;
        this.updatedAt = Instant.now();
    }

    public void reserve(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("reservation quantity must be positive");
        }
        if (getAvailableQuantity() < amount) {
            throw new IllegalArgumentException("insufficient available quantity");
        }
        this.reservedQuantity = this.reservedQuantity + amount;
        this.updatedAt = Instant.now();
    }

    public void releaseReservation(long amount) {
        requireReserved(amount);
        this.reservedQuantity = this.reservedQuantity - amount;
        this.updatedAt = Instant.now();
    }

    public void consumeReservation(long amount) {
        requireReserved(amount);
        decrease(amount);
        this.reservedQuantity = this.reservedQuantity - amount;
    }

    private void requireReserved(long amount) {
        if (amount <= 0 || this.reservedQuantity < amount) {
            throw new IllegalStateException("reserved quantity is lower than requested amount");
        }
    }

    /** Compatibility helper for legacy stock adjustment usage. */
    public void adjust(int delta) {
        if (delta >= 0) {
            increase(delta);
        } else {
            decrease(Math.abs((long) delta));
        }
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public long getQuantity() { return quantity; }
    public long getReservedQuantity() { return reservedQuantity; }
    /** Compatibility alias. */
    public int getQuantityOnHand() { return Math.toIntExact(quantity); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
