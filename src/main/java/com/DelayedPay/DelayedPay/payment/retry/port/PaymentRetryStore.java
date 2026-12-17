package com.DelayedPay.DelayedPay.payment.retry.port;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRetryStore {

    record PaymentRecord(
            UUID transactionId,
            UUID accountId,
            String accountType,
            String billerCode,
            String paymentReference,
            String customerPhone,
            String billerReference,
            BigDecimal principalAmount,
            BigDecimal feeAmount,
            BigDecimal totalAmount,
            PaymentState state,
            Instant unknownAt,
            int completedRetryAttempts) {

        public boolean isAgentTerminal() {
            return "POS_TERMINAL".equals(accountType);
        }
    }

    Optional<PaymentRecord> findByReference(String paymentReference);

    Optional<PaymentRecord> findByReferenceForUpdate(String paymentReference);

    void updatePaymentState(
            UUID transactionId,
            PaymentState state,
            String billerReference,
            String failureReason,
            Instant updatedAt);

    void updateTransactionStatus(UUID transactionId, String status);

    void recordTransition(
            UUID transactionId,
            PaymentState fromState,
            PaymentState toState,
            String trigger,
            String reason,
            Instant occurredAt);

    boolean refundExists(UUID billPaymentTransactionId);

    UUID insertRefundTransaction(PaymentRecord payment, Instant occurredAt);

    void insertRefund(
            UUID refundTransactionId, UUID billPaymentTransactionId, String reason, Instant refundedAt);
}