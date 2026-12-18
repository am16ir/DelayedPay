package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "payment_holds")
public class PaymentHold {

  @Id
  @Column(name = "hold_id", nullable = false, updatable = false)
  private UUID holdId;

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "bill_payment_transaction_id", nullable = false, unique = true, updatable = false)
  private UUID billPaymentTransactionId;

  @Column(name = "amount", precision = 12, scale = 2, nullable = false, updatable = false)
  private BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private HoldStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  protected PaymentHold() {}

  public PaymentHold(HoldStatus status, BigDecimal amount) {
    this.status = status;
    this.amount = amount;
  }

  public PaymentHold(
      UUID holdId,
      UUID accountId,
      UUID billPaymentTransactionId,
      BigDecimal amount,
      HoldStatus status,
      Instant createdAt,
      Instant resolvedAt) {
    this.holdId = holdId;
    this.accountId = accountId;
    this.billPaymentTransactionId = billPaymentTransactionId;
    this.amount = amount;
    this.status = status;
    this.createdAt = createdAt;
    this.resolvedAt = resolvedAt;
  }

  public void capture(Instant resolvedAt) {
    this.status = HoldStatus.CAPTURED;
    this.resolvedAt = Objects.requireNonNull(resolvedAt, "resolvedAt must not be null");
  }

  public void release(Instant resolvedAt) {
    this.status = HoldStatus.RELEASED;
    this.resolvedAt = Objects.requireNonNull(resolvedAt, "resolvedAt must not be null");
  }

  public UUID getHoldId() {
    return holdId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getBillPaymentTransactionId() {
    return billPaymentTransactionId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public HoldStatus getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getResolvedAt() {
    return resolvedAt;
  }
}
