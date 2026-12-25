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
        this.id = id;
        this.productId = productId;
        this.quantity = quantity;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static InventoryBalance initialize(UUID productId, long initialQuantity) {
        Instant now = Instant.now();
        return new InventoryBalance(UUID.randomUUID(), productId, initialQuantity, now, now);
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

    /** Compatibility helper for existing order module usage. */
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
    /** Compatibility alias. */
    public int getQuantityOnHand() { return Math.toIntExact(quantity); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
