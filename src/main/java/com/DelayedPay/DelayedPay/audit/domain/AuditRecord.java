package com.DelayedPay.DelayedPay.audit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "audit_logs")
public class AuditRecord {

  @Id
  @Column(name = "audit_id", nullable = false, updatable = false)
  private UUID auditId;

  @Column(name = "actor_id", length = 100, nullable = false, updatable = false)
  private String actorId;

  @Column(name = "actor_component", length = 100, nullable = false, updatable = false)
  private String actorComponent;

  @Column(name = "target_entity_type", length = 50, nullable = false, updatable = false)
  private String targetEntityType;

  @Column(name = "target_entity_id", length = 100, nullable = false, updatable = false)
  private String targetEntityId;

  @Column(name = "ledger_entry_id", unique = true, updatable = false)
  private UUID ledgerEntryId;

  @Column(name = "payment_hold_id", unique = true, updatable = false)
  private UUID paymentHoldId;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  @Column(name = "reason_code", length = 100, updatable = false)
  private String reasonCode;

  @Column(name = "details", columnDefinition = "TEXT", updatable = false)
  private String details;

  protected AuditRecord() {}

  public AuditRecord(
      UUID auditId,
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      UUID ledgerEntryId,
      UUID paymentHoldId,
      Instant occurredAt,
      String reasonCode,
      String details) {
    this.auditId = Objects.requireNonNull(auditId, "auditId must not be null");
    this.actorId = Objects.requireNonNull(actorId, "actorId must not be null");
    this.actorComponent = Objects.requireNonNull(actorComponent, "actorComponent must not be null");
    this.targetEntityType =
        Objects.requireNonNull(targetEntityType, "targetEntityType must not be null");
    this.targetEntityId = Objects.requireNonNull(targetEntityId, "targetEntityId must not be null");
    this.ledgerEntryId = ledgerEntryId;
    this.paymentHoldId = paymentHoldId;
    this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    this.reasonCode = reasonCode;
    this.details = details;
  }

  public UUID getAuditId() {
    return auditId;
  }

  public String getActorId() {
    return actorId;
  }

  public String getActorComponent() {
    return actorComponent;
  }

  public String getTargetEntityType() {
    return targetEntityType;
  }

  public String getTargetEntityId() {
    return targetEntityId;
  }

  public UUID getLedgerEntryId() {
    return ledgerEntryId;
  }

  public UUID getPaymentHoldId() {
    return paymentHoldId;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getDetails() {
    return details;
  }
}
