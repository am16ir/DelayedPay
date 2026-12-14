package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

  @Id
  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "full_name", length = 255, nullable = false)
  private String fullName;

  @Column(name = "password_hash", length = 255, nullable = false)
  private String passwordHash;

  @Column(name = "is_manually_blocked", nullable = false)
  private boolean manuallyBlocked;

  @Column(name = "velocity_blocked_until")
  private Instant velocityBlockedUntil;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected User() {}

  public User(UUID userId, String fullName, String passwordHash, Instant createdAt) {
    this(userId, fullName, passwordHash, false, null, createdAt);
  }

  public User(
      UUID userId,
      String fullName,
      String passwordHash,
      boolean manuallyBlocked,
      Instant velocityBlockedUntil,
      Instant createdAt) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.fullName = Objects.requireNonNull(fullName, "fullName must not be null");
    this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
    this.manuallyBlocked = manuallyBlocked;
    this.velocityBlockedUntil = velocityBlockedUntil;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
  }

  public boolean isBlocked(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    return manuallyBlocked || (velocityBlockedUntil != null && velocityBlockedUntil.isAfter(now));
  }

  public UUID getUserId() {
    return userId;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public boolean isManuallyBlocked() {
    return manuallyBlocked;
  }

  public void setManuallyBlocked(boolean manuallyBlocked) {
    this.manuallyBlocked = manuallyBlocked;
  }

  public Instant getVelocityBlockedUntil() {
    return velocityBlockedUntil;
  }

  public void setVelocityBlockedUntil(Instant velocityBlockedUntil) {
    this.velocityBlockedUntil = velocityBlockedUntil;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
