package com.DelayedPay.DelayedPay.reconciliation.event;

import java.time.Instant;
import java.time.LocalDate;

public record SettlementPaymentFailedEvent(
        String paymentReference,
        String billerCode,
        String reason,
        LocalDate settlementDate,
        Instant occurredAt) {}
