package com.stockpilot.catalog.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Product creation payload; SKU is normalized and immutable")
public record CreateProductRequest(
        @Schema(description = "Unique product SKU (trimmed and uppercased)", example = "SKU-100")
        @NotBlank @Size(max = 64) String sku,

        @Schema(description = "Product name", example = "Steel Bolt")
        @NotBlank @Size(max = 200) String name,

        @Schema(description = "Optional description", example = "M8 bolt")
        @Size(max = 1000) String description,

        @Schema(description = "Unit price, must be greater than zero", example = "1.25")
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal unitPrice
) {
}
