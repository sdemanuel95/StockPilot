package com.stockpilot.inventory.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record InitializeInventoryRequest(
        @NotNull @Positive Long initialQuantity,
        @Size(max = 500) String reason
) {
}
