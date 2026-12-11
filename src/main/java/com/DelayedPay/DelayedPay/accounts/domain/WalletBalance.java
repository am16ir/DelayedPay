package com.DelayedPay.DelayedPay.accounts.domain;

import java.math.BigDecimal;
import java.util.Objects;

public record WalletBalance(BigDecimal availableBalance, BigDecimal heldBalance) {

  public WalletBalance {
    Objects.requireNonNull(availableBalance, "availableBalance must not be null");
    Objects.requireNonNull(heldBalance, "heldBalance must not be null");
  }
}
