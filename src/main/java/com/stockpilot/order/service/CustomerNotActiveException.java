package com.stockpilot.order.service;

public class CustomerNotActiveException extends RuntimeException {

    private final String customerId;

    public CustomerNotActiveException(String customerId) {
        super("Customer is not active: " + customerId);
        this.customerId = customerId;
    }

    public String getCustomerId() {
        return customerId;
    }
}
