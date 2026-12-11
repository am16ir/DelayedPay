package com.DelayedPay.DelayedPay.accounts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public class WalletBalanceCalculator {

  private static final int MONETARY_SCALE = 2;

  public WalletBalance calculate(List<LedgerEntry> ledgerEntries, List<PaymentHold> paymentHolds) {
    BigDecimal ledgerNet = BigDecimal.ZERO;
    if (ledgerEntries != null) {
      for (LedgerEntry entry : ledgerEntries) {
        if (entry.getDirection() == EntryDirection.CREDIT) {
          ledgerNet = ledgerNet.add(entry.getAmount());
        } else if (entry.getDirection() == EntryDirection.DEBIT) {
          ledgerNet = ledgerNet.subtract(entry.getAmount());
        }
      }
    }

    BigDecimal rawHeldBalance = BigDecimal.ZERO;
    if (paymentHolds != null) {
      for (PaymentHold hold : paymentHolds) {
        if (hold.getStatus() == HoldStatus.ACTIVE) {
          rawHeldBalance = rawHeldBalance.add(hold.getAmount());
        }
      }
    }

    BigDecimal availableBalance =
        ledgerNet.subtract(rawHeldBalance).setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    BigDecimal heldBalance = rawHeldBalance.setScale(MONETARY_SCALE, RoundingMode.HALF_UP);

    return new WalletBalance(availableBalance, heldBalance);
  }
}
