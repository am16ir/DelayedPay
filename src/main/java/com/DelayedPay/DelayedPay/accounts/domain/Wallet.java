package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "wallets")
public class Wallet {

  @Id
  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "wallet_id", nullable = false, unique = true, updatable = false)
  private UUID walletId;

  @Column(name = "customer_id", nullable = false, unique = true, updatable = false)
  private UUID customerId;

  protected Wallet() {}

  public Wallet(UUID accountId, UUID walletId, UUID customerId) {
    this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
    this.walletId = Objects.requireNonNull(walletId, "walletId must not be null");
    this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getWalletId() {
    return walletId;
  }

  public UUID getCustomerId() {
    return customerId;
  }
}
