package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import java.math.BigDecimal;
import java.util.Objects;

public class WalletPaymentSettlementAdapter implements PaymentSettlementPort {

  public static final String ACTOR_ID = PaymentSettlementPort.RETRY_ACTOR_ID;
  public static final String ACTOR_COMPONENT = PaymentSettlementPort.RETRY_ACTOR_COMPONENT;

  private final WalletOperations walletOperations;
  private final CommissionPort commissionPort;

  public WalletPaymentSettlementAdapter(
      WalletOperations walletOperations, CommissionPort commissionPort) {
    this.walletOperations = walletOperations;
    this.commissionPort = commissionPort;
  }

  @Override
  public void settleCompleted(PaymentRecord payment, String actorId, String actorComponent) {
    Objects.requireNonNull(payment, "payment must not be null");
    Objects.requireNonNull(actorId, "actorId must not be null");
    Objects.requireNonNull(actorComponent, "actorComponent must not be null");
    walletOperations.captureHold(
        payment.transactionId(),
        payment.principalAmount(),
        payment.feeAmount(),
        actorId,
        actorComponent);

    if (payment.isAgentTerminal()
        && payment.feeAmount() != null
        && payment.feeAmount().compareTo(BigDecimal.ZERO) > 0) {
      BigDecimal commission = commissionPort.resolveCommission(payment.feeAmount());
      if (commission != null && commission.compareTo(BigDecimal.ZERO) > 0) {
        walletOperations.creditCommission(
            payment.accountId(), payment.transactionId(), commission, actorId, actorComponent);
      }
    }
  }

  @Override
  public void settleRefused(
      PaymentRecord payment,
      String reasonCode,
      String details,
      String actorId,
      String actorComponent) {
    Objects.requireNonNull(payment, "payment must not be null");
    Objects.requireNonNull(actorId, "actorId must not be null");
    Objects.requireNonNull(actorComponent, "actorComponent must not be null");
    walletOperations.releaseHold(
        payment.transactionId(),
        RetryPolicy.truncate(reasonCode, 100),
        RetryPolicy.truncate(details, RetryPolicy.MAX_REASON_LENGTH),
        actorId,
        actorComponent);
  }
}
