package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

public class JdbcPaymentRetryStore implements PaymentRetryStore {

    public static final String TRIGGER_RETRY_SCHEDULER = "RETRY_SCHEDULER";
    public static final String TRIGGER_BILLER_TIMEOUT = "BILLER_TIMEOUT";

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentRetryStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<PaymentRecord> findByReference(String paymentReference) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public Optional<PaymentRecord> findByReferenceForUpdate(String paymentReference) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void updatePaymentState(
            UUID transactionId,
            PaymentState state,
            String billerReference,
            String failureReason,
            Instant updatedAt) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void updateTransactionStatus(UUID transactionId, String status) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void recordTransition(
            UUID transactionId,
            PaymentState fromState,
            PaymentState toState,
            String trigger,
            String reason,
            Instant occurredAt) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public boolean refundExists(UUID billPaymentTransactionId) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public UUID insertRefundTransaction(PaymentRecord payment, Instant occurredAt) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void insertRefund(
            UUID refundTransactionId, UUID billPaymentTransactionId, String reason, Instant refundedAt) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}