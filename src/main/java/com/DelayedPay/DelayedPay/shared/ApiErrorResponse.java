package com.DelayedPay.DelayedPay.shared;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Standard JSON error response returned for failed requests")
public record ApiErrorResponse(
    @Schema(
            description = "Timestamp when the error response was generated",
            example = "2026-12-18T12:00:00Z",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant timestamp,
    @Schema(
            description = "HTTP status code",
            example = "400",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int status,
    @Schema(
            description = "Machine-readable error code",
            example = "BAD_REQUEST",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String error,
    @Schema(
            description = "Human-readable error message",
            example = "billRef must be non-blank and at most 100 characters",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
    @Schema(
            description = "Request path that produced the error",
            example = "/api/v1/bill-inquiries",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String path) {}
