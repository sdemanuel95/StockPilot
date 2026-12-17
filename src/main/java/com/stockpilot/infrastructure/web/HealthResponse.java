package com.stockpilot.infrastructure.web;

import java.time.Instant;

public record HealthResponse(String status, String application, Instant timestamp) {
}
