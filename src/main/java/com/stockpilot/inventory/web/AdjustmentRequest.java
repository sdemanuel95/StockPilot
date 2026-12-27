package com.stockpilot.inventory.web;

import com.stockpilot.inventory.domain.MovementType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "Manual stock adjustment; cannot consume reserved stock")
public record AdjustmentRequest(
        @Schema(description = "Direction of the adjustment", example = "DECREASE")
        @NotNull AdjustmentType type,

        @Schema(description = "Positive adjustment quantity", example = "5")
        @NotNull @Positive Long quantity,

        @Schema(description = "Mandatory explanation recorded on the movement", example = "Damaged products")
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
