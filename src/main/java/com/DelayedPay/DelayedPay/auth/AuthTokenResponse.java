package com.DelayedPay.DelayedPay.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "JWT issued after successful authentication")
public record AuthTokenResponse(
    @Schema(
            description = "Bearer access token",
            example = "eyJhbGciOiJIUzI1NiJ9.payload.signature",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String accessToken,
    @Schema(
            description = "Token type",
            example = "Bearer",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String tokenType,
    @Schema(
            description = "Token lifetime in seconds",
            example = "3600",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long expiresInSeconds,
    @Schema(
            description = "Authenticated user ID",
            example = "11111111-1111-1111-1111-111111111111",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID userId,
    @Schema(
            description = "Login identifier used to authenticate",
            example = "01012345678",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String identifier,
    @Schema(
            description = "Authenticated role",
            example = "CUSTOMER",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Role role,
    @Schema(
            description = "Linked wallet account ID; null for admin accounts",
            example = "22222222-2222-2222-2222-222222222222",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID accountId) {}
