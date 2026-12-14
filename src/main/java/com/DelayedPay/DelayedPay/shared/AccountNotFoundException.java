package com.DelayedPay.DelayedPay.shared;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException {

  private final UUID accountId;

  public AccountNotFoundException(UUID accountId) {
    super("Financial account not found: " + accountId);
    this.accountId = accountId;
  }

  public AccountNotFoundException(String message) {
    super(message);
    this.accountId = null;
  }

  public UUID getAccountId() {
    return accountId;
  }
}
