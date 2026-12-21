package com.stockpilot.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_stock")
public class InventoryStock {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "product_id", nullable = false, updatable = false, unique = true)
    private UUID productId;

    @Column(name = "quantity_on_hand", nullable = false)
    private int quantityOnHand;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryStock() {
    }

    public InventoryStock(UUID id, UUID productId, int quantityOnHand, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.productId = productId;
        this.quantityOnHand = quantityOnHand;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static InventoryStock initialize(UUID productId, int initialQuantity) {
        Instant now = Instant.now();
        return new InventoryStock(UUID.randomUUID(), productId, initialQuantity, now, now);
    }

    public void adjust(int delta) {
        int next = this.quantityOnHand + delta;
        if (next < 0) {
            throw new IllegalArgumentException("resulting quantity must not be negative");
        }
        this.quantityOnHand = next;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getProductId() {
        return productId;
    }

    public int getQuantityOnHand() {
        return quantityOnHand;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
