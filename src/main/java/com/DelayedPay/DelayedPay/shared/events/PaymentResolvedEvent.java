package com.DelayedPay.DelayedPay.shared.events;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.time.Instant;
import java.util.UUID;

public record PaymentResolvedEvent(
        String paymentReference, UUID transactionId, PaymentState finalState, Instant resolvedAt) {}