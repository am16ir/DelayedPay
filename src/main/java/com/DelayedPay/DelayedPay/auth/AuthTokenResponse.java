package com.DelayedPay.DelayedPay.auth;

import java.util.UUID;

public record AuthTokenResponse(
    String accessToken,
    String tokenType,
    long expiresInSeconds,
    UUID userId,
    String identifier,
    Role role,
    UUID accountId) {}
