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
@Table(name = "account_blocks")
public class AccountBlock {

  @Id
  @Column(name = "block_id", nullable = false, updatable = false)
  private UUID blockId;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", length = 20, nullable = false, updatable = false)
  private BlockType type;

  @Column(name = "reason", length = 500, nullable = false, updatable = false)
  private String reason;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "expires_at")
  private Instant expiresAt;

  @Column(name = "created_by", length = 100, nullable = false, updatable = false)
  private String createdBy;

  protected AccountBlock() {}

  public AccountBlock(
      UUID blockId,
      UUID userId,
      BlockType type,
      String reason,
      Instant createdAt,
      Instant expiresAt,
      String createdBy) {
    this.blockId = Objects.requireNonNull(blockId, "blockId must not be null");
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.type = Objects.requireNonNull(type, "type must not be null");
    this.reason = Objects.requireNonNull(reason, "reason must not be null");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    this.expiresAt = expiresAt;
    this.createdBy = Objects.requireNonNull(createdBy, "createdBy must not be null");
  }

  public UUID getBlockId() {
    return blockId;
  }

  public UUID getUserId() {
    return userId;
  }

  public BlockType getType() {
    return type;
  }

  public String getReason() {
    return reason;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public void setExpiresAt(Instant expiresAt) {
    this.expiresAt = expiresAt;
  }

  public String getCreatedBy() {
    return createdBy;
  }
}
