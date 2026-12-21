package com.stockpilot.inventory.web;

import jakarta.validation.constraints.NotNull;

public record AdjustStockRequest(
        @NotNull Integer delta,
        String reason
) {
}
