package com.DelayedPay.DelayedPay.reconciliation.event;

import java.time.Instant;
import java.time.LocalDate;

public record SettlementPaymentConfirmedEvent(
        String paymentReference,
        String billerCode,
        String billerReference,
        LocalDate settlementDate,
        Instant occurredAt) {}
