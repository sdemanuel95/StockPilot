package com.stockpilot.order.service;

import com.stockpilot.order.domain.OrderStatus;

public class InvalidOrderStateException extends RuntimeException {

    private final String orderId;
    private final OrderStatus currentStatus;

    public InvalidOrderStateException(String orderId, OrderStatus currentStatus) {
        super("Invalid order state transition for order " + orderId + " from status " + currentStatus);
        this.orderId = orderId;
        this.currentStatus = currentStatus;
    }

    public String getOrderId() {
        return orderId;
    }

    public OrderStatus getCurrentStatus() {
        return currentStatus;
    }
}
