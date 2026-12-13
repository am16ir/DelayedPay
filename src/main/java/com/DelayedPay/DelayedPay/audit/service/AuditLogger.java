package com.DelayedPay.DelayedPay.audit.service;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import java.util.UUID;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Transactional(propagation = Propagation.MANDATORY)
public interface AuditLogger {

  AuditRecord record(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      UUID ledgerEntryId,
      UUID paymentHoldId,
      String reasonCode,
      String details);

  default AuditRecord record(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      String reasonCode,
      String details) {
    return record(
        actorId, actorComponent, targetEntityType, targetEntityId, null, null, reasonCode, details);
  }

  default AuditRecord recordForLedgerEntry(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      UUID ledgerEntryId,
      String reasonCode,
      String details) {
    return record(
        actorId,
        actorComponent,
        targetEntityType,
        targetEntityId,
        ledgerEntryId,
        null,
        reasonCode,
        details);
  }

  default AuditRecord recordForPaymentHold(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      UUID paymentHoldId,
      String reasonCode,
      String details) {
    return record(
        actorId,
        actorComponent,
        targetEntityType,
        targetEntityId,
        null,
        paymentHoldId,
        reasonCode,
        details);
  }
}
