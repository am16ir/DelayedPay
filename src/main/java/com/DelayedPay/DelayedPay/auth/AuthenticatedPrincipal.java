package com.DelayedPay.DelayedPay.auth;

import java.util.UUID;

public record AuthenticatedPrincipal(UUID userId, String identifier, Role role, UUID accountId) {}
