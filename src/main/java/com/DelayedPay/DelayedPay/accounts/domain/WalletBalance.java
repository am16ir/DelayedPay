package com.DelayedPay.DelayedPay.accounts.domain;

import java.math.BigDecimal;

public record WalletBalance(BigDecimal availableBalance, BigDecimal heldBalance) {}
