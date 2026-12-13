package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "transactions",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uq_transactions_account_idempotency",
            columnNames = {"account_id", "idempotency_key"}))
public class Transaction {

  @Id
  @Column(name = "transaction_id", nullable = false, updatable = false)
  private UUID transactionId;

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Enumerated(EnumType.STRING)
  @Column(name = "transaction_type", length = 20, nullable = false, updatable = false)
  private TransactionType transactionType;

  @Column(name = "idempotency_key", length = 128, nullable = false, updatable = false)
  private String idempotencyKey;

  @Column(name = "principal_amount", precision = 12, scale = 2, nullable = false, updatable = false)
  private BigDecimal principalAmount;

  @Column(name = "fee_amount", precision = 12, scale = 2, nullable = false, updatable = false)
  private BigDecimal feeAmount;

  @Column(name = "total_amount", precision = 12, scale = 2, nullable = false, updatable = false)
  private BigDecimal totalAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private TransactionStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected Transaction() {}

  public Transaction(
      UUID transactionId,
      UUID accountId,
      TransactionType transactionType,
      String idempotencyKey,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount,
      TransactionStatus status,
      Instant createdAt) {
    this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
    this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
    this.transactionType =
        Objects.requireNonNull(transactionType, "transactionType must not be null");
    this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    this.principalAmount =
        Objects.requireNonNull(principalAmount, "principalAmount must not be null");
    this.feeAmount = Objects.requireNonNull(feeAmount, "feeAmount must not be null");
    this.totalAmount = Objects.requireNonNull(totalAmount, "totalAmount must not be null");
    this.status = Objects.requireNonNull(status, "status must not be null");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
  }

  public UUID getTransactionId() {
    return transactionId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public TransactionType getTransactionType() {
    return transactionType;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public BigDecimal getPrincipalAmount() {
    return principalAmount;
  }

  public BigDecimal getFeeAmount() {
    return feeAmount;
  }

  public BigDecimal getTotalAmount() {
    return totalAmount;
  }

  public TransactionStatus getStatus() {
    return status;
  }

  public void setStatus(TransactionStatus status) {
    this.status = Objects.requireNonNull(status, "status must not be null");
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
