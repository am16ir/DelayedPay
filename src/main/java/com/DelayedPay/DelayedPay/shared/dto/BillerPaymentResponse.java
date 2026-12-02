package com.DelayedPay.DelayedPay.shared.dto;

public record BillerPaymentResponse(
        String status,
        String billerReference,
        String errorCode,
        String errorMessage
) {}