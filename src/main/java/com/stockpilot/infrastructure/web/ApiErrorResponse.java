package com.stockpilot.infrastructure.web;

import java.time.Instant;
import java.util.List;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        List<FieldErrorDetail> details
) {
    public static ApiErrorResponse of(int status, String error, String code, String message, String path,
                                      List<FieldErrorDetail> details) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path,
                details == null ? List.of() : List.copyOf(details));
    }

    public record FieldErrorDetail(String field, String message) {
    }
}
