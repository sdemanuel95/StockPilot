package com.stockpilot.catalog.web;

import com.stockpilot.catalog.domain.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Product status lifecycle change")
public record ChangeProductStatusRequest(
        @Schema(description = "ACTIVE or INACTIVE", example = "INACTIVE")
        @NotNull ProductStatus status
) {
}
