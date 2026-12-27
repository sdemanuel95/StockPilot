package com.stockpilot.inventory.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "Stock receipt that increases physical quantity")
public record ReceiptRequest(
        @Schema(description = "Quantity received", example = "50")
        @NotNull @Positive Long quantity,

        @Schema(description = "Optional supplier/purchase reference", example = "PURCHASE-2026-001")
        @Size(max = 100) String reference,

        @Schema(description = "Optional reason", example = "Supplier delivery")
        @Size(max = 500) String reason
) {
}
