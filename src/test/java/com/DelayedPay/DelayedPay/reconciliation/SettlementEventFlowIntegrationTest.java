package com.DelayedPay.DelayedPay.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class SettlementEventFlowIntegrationTest {

  private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 17);

  @Autowired ApplicationEventPublisher publisher;
  @Autowired PlatformTransactionManager txManager;
  @Autowired JdbcTemplate jdbc;

  @Test
  void confirmedEventCapturesHoldOnceAndDuplicateEventIsNoOp() {
    SeededPayment payment = seedUnknownPayment("OK");

    publishConfirmed(payment, "BILLER-REF-1");

    assertPaymentState(payment.transactionId(), "COMPLETED", "BILLER-REF-1");
    assertEquals("COMPLETED", transactionStatus(payment.transactionId()));
    assertEquals("CAPTURED", holdStatus(payment.transactionId()));
    assertEquals(2, ledgerEntryCount(payment.transactionId()));
    assertEquals(1, transitionCount(payment.transactionId()));

    publishConfirmed(payment, "BILLER-REF-2");

    assertPaymentState(payment.transactionId(), "COMPLETED", "BILLER-REF-1");
    assertEquals("CAPTURED", holdStatus(payment.transactionId()));
    assertEquals(2, ledgerEntryCount(payment.transactionId()));
    assertEquals(1, transitionCount(payment.transactionId()));
  }

  @Test
  void failedEventReleasesHoldCreatesSingleRefundAndDuplicateEventIsNoOp() {
    SeededPayment payment = seedUnknownPayment("FAIL");
    String reason = "Marked FAILED in settlement file for 2026-12-17";

    publishFailed(payment, reason);

    assertPaymentState(payment.transactionId(), "REFUNDED", null);
    assertEquals(reason, failureReason(payment.transactionId()));
    assertEquals("REFUNDED", transactionStatus(payment.transactionId()));
    assertEquals("RELEASED", holdStatus(payment.transactionId()));
    assertEquals(1, refundCount(payment.transactionId()));
    assertEquals(1, refundTransactionCount(payment.accountId()));
    assertEquals(2, transitionCount(payment.transactionId()));

    publishFailed(payment, "Duplicate failure event");

    assertPaymentState(payment.transactionId(), "REFUNDED", null);
    assertEquals("RELEASED", holdStatus(payment.transactionId()));
    assertEquals(1, refundCount(payment.transactionId()));
    assertEquals(1, refundTransactionCount(payment.accountId()));
    assertEquals(2, transitionCount(payment.transactionId()));
  }

  @Test
  void exceptionInCallerTransactionRollsBackListenerSideEffects() {
    SeededPayment payment = seedUnknownPayment("ROLLBACK");

    assertThrows(
        IllegalStateException.class,
        () ->
            new TransactionTemplate(txManager)
                .executeWithoutResult(status -> {
                  publisher.publishEvent(
                      new SettlementPaymentConfirmedEvent(
                          payment.paymentReference(),
                          payment.billerCode(),
                          "BILLER-REF-ROLLBACK",
                          SETTLEMENT_DATE,
                          Instant.now()));
                  assertEquals("COMPLETED", billPaymentState(payment.transactionId()));
                  throw new IllegalStateException("force rollback");
                }));

    assertPaymentState(payment.transactionId(), "UNKNOWN", null);
    assertEquals("IN_PROGRESS", transactionStatus(payment.transactionId()));
    assertEquals("ACTIVE", holdStatus(payment.transactionId()));
    assertEquals(0, ledgerEntryCount(payment.transactionId()));
    assertEquals(0, transitionCount(payment.transactionId()));
  }

  private void publishConfirmed(SeededPayment payment, String billerReference) {
    new TransactionTemplate(txManager)
        .executeWithoutResult(status ->
            publisher.publishEvent(
                new SettlementPaymentConfirmedEvent(
                    payment.paymentReference(),
                    payment.billerCode(),
                    billerReference,
                    SETTLEMENT_DATE,
                    Instant.now())));
  }

  private void publishFailed(SeededPayment payment, String reason) {
    new TransactionTemplate(txManager)
        .executeWithoutResult(status ->
            publisher.publishEvent(
                new SettlementPaymentFailedEvent(
                    payment.paymentReference(),
                    payment.billerCode(),
                    reason,
                    SETTLEMENT_DATE,
                    Instant.now())));
  }

  private SeededPayment seedUnknownPayment(String tag) {
    UUID accountId = UUID.randomUUID();
    UUID billerId = UUID.randomUUID();
    UUID transactionId = UUID.randomUUID();
    UUID holdId = UUID.randomUUID();
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String billerCode = "B" + suffix;
    String paymentReference = "PAY-" + tag + "-" + suffix;

    new TransactionTemplate(txManager)
        .executeWithoutResult(status -> {
          jdbc.update(
              "INSERT INTO financial_accounts(account_id, account_type) VALUES (?, 'WALLET')",
              accountId);
          jdbc.update(
              "INSERT INTO billers(biller_id, code, name, category, api_version, fee_type)"
                  + " VALUES (?, ?, 'Test Biller', 'UTILITY', 'v1', 'FIXED')",
              billerId,
              billerCode);
          jdbc.update(
              "INSERT INTO transactions(transaction_id, account_id, transaction_type,"
                  + " idempotency_key, principal_amount, fee_amount, total_amount, status)"
                  + " VALUES (?, ?, 'BILL_PAYMENT', ?, 100.00, 10.00, 110.00, 'IN_PROGRESS')",
              transactionId,
              accountId,
              "IDEMP-" + suffix);
          jdbc.update(
              "INSERT INTO bill_payments(transaction_id, biller_id, payment_reference, bill_ref,"
                  + " subscriber_account, customer_phone, state)"
                  + " VALUES (?, ?, ?, 'BILL-REF', 'SUB-ACCT', '01012345678', 'UNKNOWN')",
              transactionId,
              billerId,
              paymentReference);
          jdbc.update(
              "INSERT INTO payment_holds(hold_id, account_id, bill_payment_transaction_id,"
                  + " amount, status) VALUES (?, ?, ?, 110.00, 'ACTIVE')",
              holdId,
              accountId,
              transactionId);
        });

    return new SeededPayment(paymentReference, billerCode, transactionId, accountId);
  }

  private void assertPaymentState(
      UUID transactionId, String expectedState, String expectedBillerReference) {
    assertEquals(expectedState, billPaymentState(transactionId));
    String billerReference =
        jdbc.queryForObject(
            "SELECT biller_reference FROM bill_payments WHERE transaction_id = ?",
            String.class,
            transactionId);
    assertEquals(expectedBillerReference, billerReference);
  }

  private String billPaymentState(UUID transactionId) {
    return jdbc.queryForObject(
        "SELECT state FROM bill_payments WHERE transaction_id = ?", String.class, transactionId);
  }

  private String failureReason(UUID transactionId) {
    return jdbc.queryForObject(
        "SELECT failure_reason FROM bill_payments WHERE transaction_id = ?",
        String.class,
        transactionId);
  }

  private String transactionStatus(UUID transactionId) {
    return jdbc.queryForObject(
        "SELECT status FROM transactions WHERE transaction_id = ?", String.class, transactionId);
  }

  private String holdStatus(UUID transactionId) {
    return jdbc.queryForObject(
        "SELECT status FROM payment_holds WHERE bill_payment_transaction_id = ?",
        String.class,
        transactionId);
  }

  private int ledgerEntryCount(UUID transactionId) {
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM ledger_entries WHERE transaction_id = ?",
            Integer.class,
            transactionId);
    return count == null ? 0 : count;
  }

  private int transitionCount(UUID transactionId) {
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM payment_state_transitions"
                + " WHERE bill_payment_transaction_id = ? AND \"trigger\" = 'RECONCILIATION'",
            Integer.class,
            transactionId);
    return count == null ? 0 : count;
  }

  private int refundCount(UUID transactionId) {
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM refunds WHERE bill_payment_transaction_id = ?",
            Integer.class,
            transactionId);
    return count == null ? 0 : count;
  }

  private int refundTransactionCount(UUID accountId) {
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM transactions WHERE account_id = ? AND transaction_type = 'REFUND'",
            Integer.class,
            accountId);
    return count == null ? 0 : count;
  }

  private record SeededPayment(
      String paymentReference, String billerCode, UUID transactionId, UUID accountId) {}
}
