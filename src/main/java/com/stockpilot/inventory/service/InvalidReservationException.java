package com.stockpilot.inventory.service;

public class InvalidReservationException extends RuntimeException {

    public InvalidReservationException(String productId) {
        super("No active stock reservation available to consume or release for product: " + productId);
    }
}
