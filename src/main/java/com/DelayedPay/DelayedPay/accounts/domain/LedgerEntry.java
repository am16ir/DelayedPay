package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

  @Id
  @Column(name = "entry_id", nullable = false, updatable = false)
  private UUID entryId;

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "transaction_id", nullable = false, updatable = false)
  private UUID transactionId;

  @Column(name = "reversal_of_entry_id", unique = true, updatable = false)
  private UUID reversalOfEntryId;

  @Column(name = "type", length = 20, nullable = false, updatable = false)
  private String type;

  @Enumerated(EnumType.STRING)
  @Column(name = "direction", length = 10, nullable = false, updatable = false)
  private EntryDirection direction;

  @Column(name = "amount", precision = 12, scale = 2, nullable = false, updatable = false)
  private BigDecimal amount;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected LedgerEntry() {}

  public LedgerEntry(EntryDirection direction, BigDecimal amount) {
    this.direction = direction;
    this.amount = amount;
  }

  public LedgerEntry(
      UUID entryId,
      UUID accountId,
      UUID transactionId,
      UUID reversalOfEntryId,
      String type,
      EntryDirection direction,
      BigDecimal amount,
      Instant createdAt) {
    this.entryId = entryId;
    this.accountId = accountId;
    this.transactionId = transactionId;
    this.reversalOfEntryId = reversalOfEntryId;
    this.type = type;
    this.direction = direction;
    this.amount = amount;
    this.createdAt = createdAt;
  }

  public UUID getEntryId() {
    return entryId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getTransactionId() {
    return transactionId;
  }

  public UUID getReversalOfEntryId() {
    return reversalOfEntryId;
  }

  public String getType() {
    return type;
  }

  public EntryDirection getDirection() {
    return direction;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
