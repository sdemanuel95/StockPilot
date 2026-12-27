package com.stockpilot.infrastructure.web;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Consistent error contract returned for all API failures")
public record ApiErrorResponse(
        @Schema(description = "Time when the error occurred (UTC)", example = "2026-12-27T10:15:30Z")
        Instant timestamp,

        @Schema(description = "HTTP status code", example = "409")
        int status,

        @Schema(description = "HTTP status reason phrase", example = "Conflict")
        String error,

        @Schema(description = "Stable machine-readable error code",
                example = "INSUFFICIENT_STOCK",
                allowableValues = {
                        "BAD_REQUEST", "VALIDATION_ERROR", "INTERNAL_ERROR", "DATA_INTEGRITY_VIOLATION",
                        "PRODUCT_NOT_FOUND", "DUPLICATE_SKU",
                        "CUSTOMER_NOT_FOUND", "DUPLICATE_CUSTOMER_EMAIL", "CUSTOMER_NOT_ACTIVE",
                        "INVENTORY_NOT_INITIALIZED", "INVENTORY_ALREADY_INITIALIZED",
                        "INVENTORY_STOCK_NOT_FOUND", "INVENTORY_STOCK_ALREADY_EXISTS",
                        "INSUFFICIENT_STOCK", "INVALID_RESERVATION_STATE",
                        "ORDER_NOT_FOUND", "INVALID_ORDER", "INVALID_ORDER_STATE",
                        "IDEMPOTENCY_KEY_CONFLICT"
                })
        String code,

        @Schema(description = "Human-readable explanation", example = "Insufficient available stock for product")
        String message,

        @Schema(description = "Request path that failed", example = "/api/v1/orders")
        String path,

        @ArraySchema(schema = @Schema(implementation = FieldErrorDetail.class))
        List<FieldErrorDetail> details
) {
    public static ApiErrorResponse of(int status, String error, String code, String message, String path,
                                      List<FieldErrorDetail> details) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path,
                details == null ? List.of() : List.copyOf(details));
    }

    @Schema(description = "Field-level validation failure")
    public record FieldErrorDetail(
            @Schema(description = "Field name", example = "unitPrice") String field,
            @Schema(description = "Validation message", example = "must be greater than 0") String message
    ) {
    }
}
