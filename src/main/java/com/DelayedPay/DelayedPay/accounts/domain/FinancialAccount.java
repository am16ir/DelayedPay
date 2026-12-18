package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "financial_accounts")
public class FinancialAccount {

  public static final String DEFAULT_CURRENCY = "EGP";

  @Id
  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_type", length = 20, nullable = false, updatable = false)
  private AccountType accountType;

  @Column(name = "currency", length = 3, nullable = false, updatable = false)
  private String currency;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected FinancialAccount() {}

  public FinancialAccount(
      UUID accountId, AccountType accountType, String currency, Instant createdAt) {
    this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
    this.accountType = Objects.requireNonNull(accountType, "accountType must not be null");
    this.currency = Objects.requireNonNull(currency, "currency must not be null");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
  }

  public FinancialAccount(UUID accountId, AccountType accountType, Instant createdAt) {
    this(accountId, accountType, DEFAULT_CURRENCY, createdAt);
  }

  public UUID getAccountId() {
    return accountId;
  }

  public AccountType getAccountType() {
    return accountType;
  }

  public String getCurrency() {
    return currency;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
