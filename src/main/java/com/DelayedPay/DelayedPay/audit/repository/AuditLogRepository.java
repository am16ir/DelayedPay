package com.DelayedPay.DelayedPay.audit.repository;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditRecord, UUID> {

  List<AuditRecord> findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
      String targetEntityType, String targetEntityId);
}
