package com.stockpilot.catalog.web;

import com.stockpilot.catalog.domain.ProductStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeProductStatusRequest(
        @NotNull ProductStatus status
) {
}
