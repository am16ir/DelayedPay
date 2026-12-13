package com.DelayedPay.DelayedPay.audit.service;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AuditService implements AuditLogger {

  private final AuditLogRepository auditLogRepository;
  private final Clock clock;

  public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
    this.auditLogRepository = auditLogRepository;
    this.clock = clock;
  }

  @Override
  public AuditRecord record(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      UUID ledgerEntryId,
      UUID paymentHoldId,
      String reasonCode,
      String details) {
    AuditRecord auditRecord =
        new AuditRecord(
            UUID.randomUUID(),
            actorId,
            actorComponent,
            targetEntityType,
            targetEntityId,
            ledgerEntryId,
            paymentHoldId,
            Instant.now(clock),
            reasonCode,
            details);
    return auditLogRepository.saveAndFlush(auditRecord);
  }
}
