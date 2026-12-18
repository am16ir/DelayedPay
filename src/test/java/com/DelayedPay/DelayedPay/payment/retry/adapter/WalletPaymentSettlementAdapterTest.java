package com.DelayedPay.DelayedPay.payment.retry.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfigProvider;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.PaymentRetryConfig;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort.CommissionPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class WalletPaymentSettlementAdapterTest {

  private static final Instant NOW = Instant.parse("2026-12-17T20:00:00Z");

  @Test
  void settleCompleted_walletPayment_capturesHoldAndNeverCallsCommissionPort() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("WALLET", "100.00", "5.00");

    adapter.settleCompleted(payment);

    verify(walletOps)
        .captureHold(
            eq(payment.transactionId()),
            eq(new BigDecimal("100.00")),
            eq(new BigDecimal("5.00")),
            eq(WalletPaymentSettlementAdapter.ACTOR_ID),
            eq(WalletPaymentSettlementAdapter.ACTOR_COMPONENT));
    verifyNoInteractions(commissionPort);
    verify(walletOps, never()).creditCommission(any(), any(), any(), any(), any());
    verify(walletOps, never()).releaseHold(any(), any(), any(), any(), any());
  }

  @Test
  void settleCompleted_posTerminalWithZeroFee_skipsCommissionCompletely() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("POS_TERMINAL", "100.00", "0.00");

    adapter.settleCompleted(payment);

    verify(walletOps)
        .captureHold(
            eq(payment.transactionId()),
            eq(new BigDecimal("100.00")),
            eq(new BigDecimal("0.00")),
            eq(WalletPaymentSettlementAdapter.ACTOR_ID),
            eq(WalletPaymentSettlementAdapter.ACTOR_COMPONENT));
    verifyNoInteractions(commissionPort);
    verify(walletOps, never()).creditCommission(any(), any(), any(), any(), any());
  }

  @Test
  void settleCompleted_posTerminalWithPositiveFee_creditsCommission() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    when(commissionPort.resolveCommission(new BigDecimal("10.00")))
        .thenReturn(new BigDecimal("2.50"));
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("POS_TERMINAL", "100.00", "10.00");

    adapter.settleCompleted(payment);

    verify(walletOps)
        .captureHold(
            eq(payment.transactionId()),
            eq(new BigDecimal("100.00")),
            eq(new BigDecimal("10.00")),
            eq(WalletPaymentSettlementAdapter.ACTOR_ID),
            eq(WalletPaymentSettlementAdapter.ACTOR_COMPONENT));
    verify(commissionPort).resolveCommission(new BigDecimal("10.00"));
    verify(walletOps)
        .creditCommission(
            eq(payment.accountId()),
            eq(payment.transactionId()),
            eq(new BigDecimal("2.50")),
            eq(WalletPaymentSettlementAdapter.ACTOR_ID),
            eq(WalletPaymentSettlementAdapter.ACTOR_COMPONENT));
  }

  @Test
  void settleCompleted_withExplicitActor_usesProvidedActorForCaptureAndCommission() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    when(commissionPort.resolveCommission(new BigDecimal("10.00")))
        .thenReturn(new BigDecimal("2.50"));
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("POS_TERMINAL", "100.00", "10.00");

    adapter.settleCompleted(payment, "SYSTEM", "RECONCILIATION");

    verify(walletOps)
        .captureHold(
            eq(payment.transactionId()),
            eq(new BigDecimal("100.00")),
            eq(new BigDecimal("10.00")),
            eq("SYSTEM"),
            eq("RECONCILIATION"));
    verify(walletOps)
        .creditCommission(
            eq(payment.accountId()),
            eq(payment.transactionId()),
            eq(new BigDecimal("2.50")),
            eq("SYSTEM"),
            eq("RECONCILIATION"));
  }

  @Test
  void settleRefused_withExplicitActor_usesProvidedActor() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("POS_TERMINAL", "100.00", "10.00");

    adapter.settleRefused(
        payment, "SETTLEMENT_FAILED", "failed during reconciliation", "SYSTEM", "RECONCILIATION");

    verify(walletOps)
        .releaseHold(
            eq(payment.transactionId()),
            eq("SETTLEMENT_FAILED"),
            eq("failed during reconciliation"),
            eq("SYSTEM"),
            eq("RECONCILIATION"));
    verifyNoInteractions(commissionPort);
  }

  @Test
  void settleRefused_releasesHoldWithoutCaptureOrCommission() {
    WalletOperations walletOps = mock(WalletOperations.class);
    CommissionPort commissionPort = mock(CommissionPort.class);
    WalletPaymentSettlementAdapter adapter =
        new WalletPaymentSettlementAdapter(walletOps, commissionPort);
    PaymentRecord payment = payment("POS_TERMINAL", "100.00", "10.00");

    adapter.settleRefused(payment, "R".repeat(120), "declined by biller");

    assertEquals("RETRY_SCHEDULER", WalletPaymentSettlementAdapter.ACTOR_ID);
    assertEquals("RETRY_SCHEDULER", WalletPaymentSettlementAdapter.ACTOR_COMPONENT);
    verify(walletOps)
        .releaseHold(
            eq(payment.transactionId()),
            eq("R".repeat(100)),
            eq("declined by biller"),
            eq("RETRY_SCHEDULER"),
            eq("RETRY_SCHEDULER"));
    verify(walletOps, never()).captureHold(any(), any(), any(), any(), any());
    verify(walletOps, never()).creditCommission(any(), any(), any(), any(), any());
    verifyNoInteractions(commissionPort);
  }

  @SuppressWarnings("unchecked")
  @Test
  void defaultCommissionPort_throwsIllegalStateExceptionWhenFeeConfigProviderMissing() {
    ObjectProvider<FeeConfigProvider> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(null);
    CommissionPort commissionPort = new PaymentRetryConfig().commissionPort(provider);

    assertThrows(
        IllegalStateException.class,
        () -> commissionPort.resolveCommission(new BigDecimal("5.00")));
  }

  private static PaymentRecord payment(String accountType, String principal, String fee) {
    BigDecimal p = new BigDecimal(principal);
    BigDecimal f = new BigDecimal(fee);
    return new PaymentRecord(
        UUID.randomUUID(),
        UUID.randomUUID(),
        accountType,
        "ELECTROCO",
        "PAY-200",
        "01012345678",
        null,
        p,
        f,
        p.add(f),
        PaymentState.UNKNOWN,
        NOW,
        0);
  }
}
