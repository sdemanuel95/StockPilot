package com.stockpilot.inventory.service;

public class InventoryStockAlreadyExistsException extends RuntimeException {

    private final String productId;

    public InventoryStockAlreadyExistsException(String productId) {
        super("Inventory stock already exists for product: " + productId);
        this.productId = productId;
    }

    public String getProductId() {
        return productId;
    }
}
