package com.DelayedPay.DelayedPay.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class AuditServiceTest {

  @Autowired private AuditService auditService;

  @Autowired private AuditLogRepository auditLogRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private Clock clock;

  @Test
  @DisplayName("Clock bean should be configured with Africa/Cairo timezone")
  void shouldConfigureClockWithCairoZone() {
    assertThat(clock.getZone()).isEqualTo(ClockConfig.CAIRO_ZONE);
  }

  @Test
  @DisplayName("Calling AuditService without an active transaction must fail (MANDATORY)")
  void shouldRejectInvocationWithoutActiveTransaction() {
    String targetId = UUID.randomUUID().toString();

    assertThatThrownBy(() ->
            auditService.record(
                "user-1",
                "WalletService",
                "WALLET",
                targetId,
                "TOP_UP",
                "Attempt without transaction"))
        .isInstanceOf(IllegalTransactionStateException.class);
  }

  @Test
  @DisplayName("Audit record should persist inside an active transaction and commit cleanly")
  void shouldPersistAuditRecordWithinActiveTransaction() {
    String targetId = UUID.randomUUID().toString();

    AuditRecord saved =
        transactionTemplate.execute(status ->
            auditService.record(
                "admin-42",
                "KycService",
                "KYC_REQUEST",
                targetId,
                "KYC_APPROVED",
                "Approved national ID and live selfie"));

    assertThat(saved).isNotNull();
    Optional<AuditRecord> reloaded = auditLogRepository.findById(saved.getAuditId());
    assertThat(reloaded).isPresent();
    assertThat(reloaded.get().getActorId()).isEqualTo("admin-42");
    assertThat(reloaded.get().getActorComponent()).isEqualTo("KycService");
    assertThat(reloaded.get().getTargetEntityType()).isEqualTo("KYC_REQUEST");
    assertThat(reloaded.get().getTargetEntityId()).isEqualTo(targetId);
    assertThat(reloaded.get().getLedgerEntryId()).isNull();
    assertThat(reloaded.get().getPaymentHoldId()).isNull();
    assertThat(reloaded.get().getReasonCode()).isEqualTo("KYC_APPROVED");
    assertThat(reloaded.get().getDetails()).isEqualTo("Approved national ID and live selfie");
    assertThat(reloaded.get().getOccurredAt()).isNotNull();
  }

  @Test
  @DisplayName("PostgreSQL trigger must block UPDATE and DELETE on audit_logs")
  void shouldBlockUpdateAndDeleteViaImmutabilityTrigger() {
    String targetId = UUID.randomUUID().toString();

    AuditRecord saved =
        transactionTemplate.execute(status ->
            auditService.record(
                "customer-99",
                "PaymentService",
                "TRANSACTION",
                targetId,
                "BILL_PAYMENT_INITIATED",
                "Immutable audit row"));

    assertThat(saved).isNotNull();
    UUID auditId = saved.getAuditId();

    assertThatThrownBy(() ->
            jdbcTemplate.update(
                "UPDATE audit_logs SET details = 'tampered' WHERE audit_id = ?", auditId))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("Table audit_logs is append-only");

    assertThatThrownBy(
            () -> jdbcTemplate.update("DELETE FROM audit_logs WHERE audit_id = ?", auditId))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("Table audit_logs is append-only");
  }

  @Test
  @DisplayName("Audit record must roll back when enclosing caller transaction throws an exception")
  void shouldRollBackAuditRecordWhenCallerTransactionFails() {
    String targetId = UUID.randomUUID().toString();
    AtomicReference<UUID> generatedAuditId = new AtomicReference<>();

    assertThatThrownBy(() ->
            transactionTemplate.executeWithoutResult(status -> {
              AuditRecord record =
                  auditService.record(
                      "customer-77",
                      "WalletService",
                      "WALLET",
                      targetId,
                      "DEBIT_ATTEMPT",
                      "Should roll back on downstream error");
              generatedAuditId.set(record.getAuditId());
              throw new IllegalStateException("Simulated downstream failure");
            }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Simulated downstream failure");

    assertThat(generatedAuditId.get()).isNotNull();
    assertThat(auditLogRepository.findById(generatedAuditId.get())).isEmpty();
  }
}
