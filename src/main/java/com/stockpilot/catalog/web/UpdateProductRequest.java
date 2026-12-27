package com.stockpilot.catalog.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Editable product fields; SKU and status cannot be changed here")
public record UpdateProductRequest(
        @Schema(description = "Product name", example = "Steel Bolt")
        @NotBlank @Size(max = 200) String name,

        @Schema(description = "Optional description", example = "M8 bolt")
        @Size(max = 1000) String description,

        @Schema(description = "Unit price, must be greater than zero", example = "1.30")
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal unitPrice
) {
}
