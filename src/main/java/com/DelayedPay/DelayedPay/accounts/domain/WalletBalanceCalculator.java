package com.DelayedPay.DelayedPay.accounts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

public class WalletBalanceCalculator {

  private static final int MONETARY_SCALE = 2;

  public WalletBalance calculate(List<LedgerEntry> ledgerEntries, List<PaymentHold> paymentHolds) {
    BigDecimal ledgerNet = sumLedgerEntries(ledgerEntries);
    BigDecimal rawHeldBalance = sumActiveHolds(paymentHolds);

    BigDecimal availableBalance = normalize(ledgerNet.subtract(rawHeldBalance));
    BigDecimal heldBalance = normalize(rawHeldBalance);

    return new WalletBalance(availableBalance, heldBalance);
  }

  private BigDecimal sumLedgerEntries(List<LedgerEntry> ledgerEntries) {
    return Objects.requireNonNullElse(ledgerEntries, List.<LedgerEntry>of()).stream()
        .map(this::signedAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private BigDecimal sumActiveHolds(List<PaymentHold> paymentHolds) {
    return Objects.requireNonNullElse(paymentHolds, List.<PaymentHold>of()).stream()
        .filter(hold -> hold.getStatus() == HoldStatus.ACTIVE)
        .map(PaymentHold::getAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private BigDecimal signedAmount(LedgerEntry entry) {
    return switch (entry.getDirection()) {
      case CREDIT -> entry.getAmount();
      case DEBIT -> entry.getAmount().negate();
    };
  }

  private BigDecimal normalize(BigDecimal amount) {
    return amount.setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
  }
}
