package com.DelayedPay.DelayedPay.shared.dto;

public record BillerCallbackPayload(
        String callbackId,
        String paymentReference,
        String status,
        String reason
) {}