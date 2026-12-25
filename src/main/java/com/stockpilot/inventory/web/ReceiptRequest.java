package com.stockpilot.inventory.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReceiptRequest(
        @NotNull @Positive Long quantity,
        @Size(max = 100) String reference,
        @Size(max = 500) String reason
) {
}
