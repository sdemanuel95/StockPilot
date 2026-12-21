package com.stockpilot.inventory.service;

public class InventoryStockNotFoundException extends RuntimeException {

    private final String productId;

    public InventoryStockNotFoundException(String productId) {
        super("Inventory stock not found for product: " + productId);
        this.productId = productId;
    }

    public String getProductId() {
        return productId;
    }
}
