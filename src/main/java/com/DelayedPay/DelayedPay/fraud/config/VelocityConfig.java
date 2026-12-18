package com.DelayedPay.DelayedPay.fraud.config;

public record VelocityConfig(int maxAttempts, int windowSeconds, int blockMinutes) {}
