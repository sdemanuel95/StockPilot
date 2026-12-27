package com.stockpilot.inventory.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "One-time inventory initialization for a product")
public record InitializeInventoryRequest(
        @Schema(description = "Initial physical quantity", example = "100")
        @NotNull @Positive Long initialQuantity,

        @Schema(description = "Optional reason recorded on the INITIALIZATION movement", example = "Initial warehouse count")
        @Size(max = 500) String reason
) {
}
