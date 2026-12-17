package com.DelayedPay.DelayedPay.payment.retry.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.Invocation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcPaymentRetryStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-17T20:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void findByReferenceForUpdate_joinsBillersAndFinancialAccountsAndLocksRow() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq("PAY-100")))
                .thenReturn(List.of());
        JdbcPaymentRetryStore store = new JdbcPaymentRetryStore(jdbcTemplate);

        assertTrue(store.findByReferenceForUpdate("PAY-100").isEmpty());

        Invocation call = findLastCall(jdbcTemplate, "query");
        String sql = ((String) call.getArgument(0)).toUpperCase(Locale.ROOT);
        assertTrue(sql.contains("JOIN BILLERS"));
        assertTrue(sql.contains("CODE"));
        assertTrue(sql.contains("JOIN FINANCIAL_ACCOUNTS"));
        assertTrue(sql.contains("FOR UPDATE"));
    }

    @Test
    void recordTransition_quotesTriggerAndTruncatesReasonTo500Chars() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JdbcPaymentRetryStore store = new JdbcPaymentRetryStore(jdbcTemplate);
        String longReason = "r".repeat(650);

        store.recordTransition(
                UUID.randomUUID(),
                PaymentState.UNKNOWN,
                PaymentState.UNKNOWN,
                JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER,
                longReason,
                NOW);

        Invocation call = findLastCall(jdbcTemplate, "update");
        String sql = call.getArgument(0);
        assertTrue(sql.contains("\"trigger\""));
        assertTrue(containsStringWithLength(call, RetryPolicy.MAX_REASON_LENGTH, 'r'));
    }

    @Test
    void updatePaymentState_truncatesBillerReferenceAndFailureReason() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JdbcPaymentRetryStore store = new JdbcPaymentRetryStore(jdbcTemplate);
        String longBillerRef = "b".repeat(200);
        String longReason = "f".repeat(620);

        store.updatePaymentState(
                UUID.randomUUID(), PaymentState.FAILED, longBillerRef, longReason, NOW);

        Invocation call = findLastCall(jdbcTemplate, "update");
        assertTrue(containsStringWithLength(call, RetryPolicy.MAX_BILLER_REF_LENGTH, 'b'));
        assertTrue(containsStringWithLength(call, RetryPolicy.MAX_REASON_LENGTH, 'f'));
    }

    @Test
    void insertRefundTransaction_andInsertRefund_writeExpectedRows() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JdbcPaymentRetryStore store = new JdbcPaymentRetryStore(jdbcTemplate);
        PaymentRecord payment = samplePayment();

        UUID refundTxId = store.insertRefundTransaction(payment, NOW);
        Invocation txCall = findLastCall(jdbcTemplate, "update");
        String txSql = ((String) txCall.getArgument(0)).toUpperCase(Locale.ROOT);
        Object[] txArgs = flattenedArgs(txCall);

        assertTrue(txSql.contains("INSERT INTO TRANSACTIONS"));
        assertTrue(containsValue(txArgs, refundTxId));
        assertTrue(containsValue(txArgs, "REFUND"));
        assertTrue(containsValue(txArgs, "REFUNDED"));
        assertTrue(containsValue(txArgs, "REFUND:PAY-100"));

        String longReason = "e".repeat(600);
        store.insertRefund(refundTxId, payment.transactionId(), longReason, NOW);
        Invocation refundCall = findLastCall(jdbcTemplate, "update");
        String refundSql = ((String) refundCall.getArgument(0)).toUpperCase(Locale.ROOT);
        Object[] refundArgs = flattenedArgs(refundCall);

        assertTrue(refundSql.contains("INSERT INTO REFUNDS"));
        assertTrue(containsValue(refundArgs, refundTxId));
        assertTrue(containsValue(refundArgs, payment.transactionId()));
        assertTrue(containsStringWithLength(refundCall, RetryPolicy.MAX_REASON_LENGTH, 'e'));
    }

    @Test
    void refundExists_mapsDatabaseCount() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UUID txId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(txId)))
                .thenReturn(1, 0);
        JdbcPaymentRetryStore store = new JdbcPaymentRetryStore(jdbcTemplate);

        assertTrue(store.refundExists(txId));
        assertFalse(store.refundExists(txId));
    }

    private static PaymentRecord samplePayment() {
        return new PaymentRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "WALLET",
                "ELECTROCO",
                "PAY-100",
                "01012345678",
                null,
                new BigDecimal("100.00"),
                new BigDecimal("5.00"),
                new BigDecimal("105.00"),
                PaymentState.UNKNOWN,
                NOW,
                0);
    }

    private static Invocation findLastCall(JdbcTemplate mock, String methodName) {
        List<Invocation> calls =
                mockingDetails(mock).getInvocations().stream()
                        .filter(i -> i.getMethod().getName().equals(methodName))
                        .toList();
        assertFalse(calls.isEmpty(), "Expected invocation of JdbcTemplate." + methodName);
        return calls.get(calls.size() - 1);
    }

    private static Object[] flattenedArgs(Invocation call) {
        Object[] raw = call.getRawArguments();
        if (raw.length >= 2 && raw[raw.length - 1] instanceof Object[] varargs) {
            return varargs;
        }
        return Arrays.copyOfRange(raw, 1, raw.length);
    }

    private static boolean containsValue(Object[] args, Object target) {
        return Arrays.stream(args).anyMatch(target::equals);
    }

    private static boolean containsStringWithLength(
            Invocation call, int expectedLength, char fillChar) {
        String expected = String.valueOf(fillChar).repeat(expectedLength);
        return Arrays.stream(flattenedArgs(call))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .anyMatch(s -> s.equals(expected) && s.length() == expectedLength);
    }
}