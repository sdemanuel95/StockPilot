package com.stockpilot.order.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

@Schema(description = "Order creation payload; stock is reserved atomically for all items")
public record CreateOrderRequest(
        @Schema(description = "Active customer identifier", example = "11111111-1111-1111-1111-111111111111")
        @NotNull UUID customerId,

        @Schema(description = "Non-empty list of distinct active products")
        @NotEmpty @Valid List<CreateOrderItemRequest> items
) {
}
