package com.stockpilot.inventory.service;

public class InventoryAlreadyInitializedException extends RuntimeException {
    private final String productId;
    public InventoryAlreadyInitializedException(String productId) {
        super("Inventory already initialized for product: " + productId);
        this.productId = productId;
    }
    public String getProductId() { return productId; }
}
