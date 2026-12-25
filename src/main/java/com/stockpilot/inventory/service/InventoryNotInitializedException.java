package com.stockpilot.inventory.service;

public class InventoryNotInitializedException extends RuntimeException {
    private final String productId;
    public InventoryNotInitializedException(String productId) {
        super("Inventory not initialized for product: " + productId);
        this.productId = productId;
    }
    public String getProductId() { return productId; }
}
