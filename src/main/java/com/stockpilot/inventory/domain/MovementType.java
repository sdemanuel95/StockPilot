package com.stockpilot.inventory.domain;

public enum MovementType {
    INITIALIZATION,
    RECEIPT,
    ADJUSTMENT_INCREASE,
    ADJUSTMENT_DECREASE,
    RESERVATION,
    RESERVATION_CONSUME,
    RESERVATION_RELEASE
}
