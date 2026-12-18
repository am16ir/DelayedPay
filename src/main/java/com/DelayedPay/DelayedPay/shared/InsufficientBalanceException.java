package com.DelayedPay.DelayedPay.shared;

import java.math.BigDecimal;
import java.util.UUID;

public class InsufficientBalanceException extends RuntimeException {

  private final UUID accountId;
  private final BigDecimal availableBalance;
  private final BigDecimal requestedAmount;

  public InsufficientBalanceException(
      UUID accountId, BigDecimal availableBalance, BigDecimal requestedAmount) {
    super(
        "Insufficient available balance on account "
            + accountId
            + ": available="
            + availableBalance
            + ", requested="
            + requestedAmount);
    this.accountId = accountId;
    this.availableBalance = availableBalance;
    this.requestedAmount = requestedAmount;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public BigDecimal getAvailableBalance() {
    return availableBalance;
  }

  public BigDecimal getRequestedAmount() {
    return requestedAmount;
  }
}
