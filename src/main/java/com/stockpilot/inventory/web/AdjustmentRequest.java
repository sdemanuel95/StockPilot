package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.MovementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AdjustmentRequest(
        @NotNull AdjustmentType type,
        @NotNull @Positive Long quantity,
        @NotBlank @Size(max = 500) String reason
) {
    public enum AdjustmentType {
        INCREASE,
        DECREASE
    }

    public MovementType toMovementType() {
        return type == AdjustmentType.INCREASE ? MovementType.ADJUSTMENT_INCREASE : MovementType.ADJUSTMENT_DECREASE;
    }
}
