package com.DelayedPay.DelayedPay.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentReferenceException;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.HoldSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.LedgerEntrySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationAttemptSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.StateTransitionSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Header;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.TimelineEntry;
import com.DelayedPay.DelayedPay.payment.domain.PaymentInitiator;
import com.DelayedPay.DelayedPay.payment.domain.PaymentNotFoundException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.repository.PaymentHistoryRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentHistoryServiceTest {

  private static final UUID SUPPORT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID AGENT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID TERMINAL_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
  private static final UUID CUSTOMER_ACCOUNT_ID =
      UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
  private static final UUID AGENT_ACCOUNT_ID =
      UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

  private static final String REFERENCE = "PAY-2026-0001";
  private static final Instant NOW = Instant.parse("2026-12-16T10:15:30Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Africa/Cairo"));

  private InMemoryPaymentHistoryRepository repository;
  private RecordingAuditLogger auditLogger;
  private PaymentHistoryService service;

  @BeforeEach
  void setUp() {
    repository = new InMemoryPaymentHistoryRepository();
    auditLogger = new RecordingAuditLogger();
    service = new PaymentHistoryService(repository, auditLogger, CLOCK);
  }

  @Test
  void searchesWithTrimmedReferenceCaseInsensitively() {
    repository.add(customerSnapshot());

    PaymentHistoryView view = service.search("  pay-2026-0001  ", SUPPORT_ID);

    assertThat(view.header().paymentReference()).isEqualTo(REFERENCE);
    assertThat(repository.queries()).containsExactly("pay-2026-0001");
  }

  @Test
  void rejectsInvalidReferencesWithoutQueryingTheRepository() {
    for (String invalid : List.of("", "   ", "PAY 2026", "PAY@2026", "PAY", "PAY-2026-0001!")) {
      assertThatThrownBy(() -> service.search(invalid, SUPPORT_ID))
          .isInstanceOf(InvalidPaymentReferenceException.class);
    }
    assertThatThrownBy(() -> service.search(null, SUPPORT_ID))
        .isInstanceOf(InvalidPaymentReferenceException.class);

    assertThat(repository.queries()).isEmpty();
  }

  @Test
  void throwsPaymentNotFoundAndAuditsTheSearchedReference() {
    assertThatThrownBy(() -> service.search("PAY-2026-9999", SUPPORT_ID))
        .isInstanceOf(PaymentNotFoundException.class)
        .hasMessageContaining("PAY-2026-9999")
        .satisfies(exception ->
            assertThat(((PaymentNotFoundException) exception).getSearchedReference())
                .isEqualTo("PAY-2026-9999"));

    assertThat(auditLogger.calls).hasSize(1);
    AuditCall call = auditLogger.calls.get(0);
    assertThat(call.actorId()).isEqualTo(SUPPORT_ID.toString());
    assertThat(call.actorComponent()).isEqualTo(PaymentHistoryService.ACTOR_COMPONENT);
    assertThat(call.targetEntityType()).isEqualTo(PaymentHistoryService.TARGET_ENTITY_TYPE);
    assertThat(call.targetEntityId()).isEqualTo("PAY-2026-9999");
    assertThat(call.reasonCode()).isEqualTo(PaymentHistoryService.SEARCH_NOT_FOUND);
    assertThat(call.details()).contains("PAY-2026-9999", "result=NOT_FOUND");
  }

  @Test
  void auditsSuccessfulSearches() {
    repository.add(customerSnapshot());

    service.search(REFERENCE, SUPPORT_ID);

    assertThat(auditLogger.calls).hasSize(1);
    AuditCall call = auditLogger.calls.get(0);
    assertThat(call.actorId()).isEqualTo(SUPPORT_ID.toString());
    assertThat(call.actorComponent()).isEqualTo(PaymentHistoryService.ACTOR_COMPONENT);
    assertThat(call.targetEntityType()).isEqualTo(PaymentHistoryService.TARGET_ENTITY_TYPE);
    assertThat(call.targetEntityId()).isEqualTo(REFERENCE);
    assertThat(call.reasonCode()).isEqualTo(PaymentHistoryService.SEARCH_FOUND);
    assertThat(call.details()).contains(REFERENCE, "result=FOUND");
  }

  @Test
  void mapsCompletedAgentPaymentHeaderIncludingBillerReferenceAgentAndCommission() {
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.AGENT_TERMINAL,
            AGENT_ID,
            TERMINAL_ID,
            new BigDecimal("12.00"),
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            completedTimeline(),
            List.of(),
            List.of()));

    Header header = service.search(REFERENCE, SUPPORT_ID).header();

    assertThat(header.paymentReference()).isEqualTo(REFERENCE);
    assertThat(header.billerName()).isEqualTo("ElectroCo");
    assertThat(header.principalAmount()).isEqualByComparingTo("100.00");
    assertThat(header.feeAmount()).isEqualByComparingTo("5.00");
    assertThat(header.totalAmount()).isEqualByComparingTo("105.00");
    assertThat(header.currentState()).isEqualTo(PaymentState.COMPLETED);
    assertThat(header.asOf()).isEqualTo(NOW);
    assertThat(header.initiator()).isEqualTo(PaymentInitiator.AGENT_TERMINAL);
    assertThat(header.createdAt()).isEqualTo(NOW.minusSeconds(3600));
    assertThat(header.customerPhoneMasked()).isEqualTo("010****5678");
    assertThat(header.billerReference()).isEqualTo("ELC-REF-9");
    assertThat(header.agentId()).isEqualTo(AGENT_ID);
    assertThat(header.posTerminalId()).isEqualTo(TERMINAL_ID);
    assertThat(header.agentCommission()).isEqualTo("12.00");
  }

  @Test
  void omitsAgentFieldsForCustomerInitiatedPayments() {
    repository.add(customerSnapshot());

    Header header = service.search(REFERENCE, SUPPORT_ID).header();

    assertThat(header.agentId()).isNull();
    assertThat(header.posTerminalId()).isNull();
    assertThat(header.agentCommission()).isNull();
  }

  @Test
  void showsNotAvailableWhenTheBillerHasNotReturnedAReference() {
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            null,
            "01012345678",
            capturedHold(),
            completedTimeline(),
            List.of(),
            List.of()));

    Header header = service.search(REFERENCE, SUPPORT_ID).header();

    assertThat(header.billerReference()).isEqualTo("Not available");
  }

  @Test
  void showsNotCreditedWhenAnAgentPaymentIsNotCompleted() {
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.FAILED,
            PaymentInitiator.AGENT_TERMINAL,
            AGENT_ID,
            TERMINAL_ID,
            new BigDecimal("12.00"),
            "ELC-REF-9",
            "01012345678",
            null,
            failedTimeline(),
            List.of(),
            List.of()));

    Header header = service.search(REFERENCE, SUPPORT_ID).header();

    assertThat(header.agentId()).isEqualTo(AGENT_ID);
    assertThat(header.posTerminalId()).isEqualTo(TERMINAL_ID);
    assertThat(header.agentCommission()).isEqualTo("Not credited");
  }

  @Test
  void masksCustomerPhoneNumber() {
    repository.add(customerSnapshot());

    Header header = service.search(REFERENCE, SUPPORT_ID).header();

    assertThat(header.customerPhoneMasked()).isEqualTo("010****5678");
  }

  @Test
  void sortsTimelineChronologically() {
    List<StateTransitionSnapshot> outOfOrder =
        List.of(
            new StateTransitionSnapshot(
                PaymentState.SENT_TO_BILLER,
                PaymentState.COMPLETED,
                NOW.minusSeconds(10),
                "BILLER_CALLBACK",
                null),
            new StateTransitionSnapshot(
                PaymentState.INITIATED,
                PaymentState.FUNDS_HELD,
                NOW.minusSeconds(60),
                "CUSTOMER_APP",
                null),
            new StateTransitionSnapshot(
                PaymentState.FUNDS_HELD,
                PaymentState.SENT_TO_BILLER,
                NOW.minusSeconds(30),
                "SYSTEM",
                null));
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            outOfOrder,
            List.of(),
            List.of()));

    List<TimelineEntry> timeline = service.search(REFERENCE, SUPPORT_ID).timeline();

    assertThat(timeline)
        .extracting(TimelineEntry::toState)
        .containsExactly(
            PaymentState.FUNDS_HELD, PaymentState.SENT_TO_BILLER, PaymentState.COMPLETED);
  }

  @Test
  void includesUnknownRetriesAndReconciliationInTheTimeline() {
    List<StateTransitionSnapshot> timeline =
        List.of(
            new StateTransitionSnapshot(
                PaymentState.INITIATED,
                PaymentState.SENT_TO_BILLER,
                NOW.minusSeconds(100),
                "CUSTOMER_APP",
                null),
            new StateTransitionSnapshot(
                PaymentState.SENT_TO_BILLER,
                PaymentState.UNKNOWN,
                NOW.minusSeconds(90),
                "SYSTEM",
                "BILLER_TIMEOUT"),
            new StateTransitionSnapshot(
                PaymentState.UNKNOWN,
                PaymentState.UNKNOWN,
                NOW.minusSeconds(60),
                "RETRY_SCHEDULER",
                "RETRY_1_MINUTE"),
            new StateTransitionSnapshot(
                PaymentState.UNKNOWN,
                PaymentState.UNKNOWN,
                NOW.minusSeconds(30),
                "RETRY_SCHEDULER",
                "RETRY_5_MINUTES"),
            new StateTransitionSnapshot(
                PaymentState.UNKNOWN,
                PaymentState.UNKNOWN,
                NOW.minusSeconds(10),
                "RETRY_SCHEDULER",
                "RETRY_15_MINUTES"),
            new StateTransitionSnapshot(
                PaymentState.UNKNOWN,
                PaymentState.UNKNOWN,
                NOW,
                "RECONCILIATION",
                "NIGHTLY_RECONCILIATION"));
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.UNKNOWN,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            timeline,
            List.of(),
            List.of()));

    List<TimelineEntry> result = service.search(REFERENCE, SUPPORT_ID).timeline();

    assertThat(result)
        .extracting(TimelineEntry::trigger)
        .containsExactly(
            "CUSTOMER_APP",
            "SYSTEM",
            "RETRY_SCHEDULER",
            "RETRY_SCHEDULER",
            "RETRY_SCHEDULER",
            "RECONCILIATION");
    assertThat(result)
        .extracting(TimelineEntry::reason)
        .contains(
            "RETRY_1_MINUTE", "RETRY_5_MINUTES", "RETRY_15_MINUTES", "NIGHTLY_RECONCILIATION");
  }

  @Test
  void includesLinkedLedgerEntriesSortedByTimestamp() {
    LedgerEntrySnapshot commission =
        new LedgerEntrySnapshot(
            UUID.fromString("11111111-1111-1111-1111-111111111111"),
            "AGENT_COMMISSION",
            EntryDirection.CREDIT,
            new BigDecimal("12.00"),
            AGENT_ACCOUNT_ID,
            NOW.minusSeconds(10));
    LedgerEntrySnapshot bill =
        new LedgerEntrySnapshot(
            UUID.fromString("22222222-2222-2222-2222-222222222222"),
            "BILL_PAYMENT",
            EntryDirection.DEBIT,
            new BigDecimal("100.00"),
            CUSTOMER_ACCOUNT_ID,
            NOW.minusSeconds(20));
    LedgerEntrySnapshot fee =
        new LedgerEntrySnapshot(
            UUID.fromString("33333333-3333-3333-3333-333333333333"),
            "SERVICE_FEE",
            EntryDirection.DEBIT,
            new BigDecimal("5.00"),
            CUSTOMER_ACCOUNT_ID,
            NOW.minusSeconds(15));
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.AGENT_TERMINAL,
            AGENT_ID,
            TERMINAL_ID,
            new BigDecimal("12.00"),
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            completedTimeline(),
            List.of(commission, bill, fee),
            List.of()));

    PaymentHistoryView view = service.search(REFERENCE, SUPPORT_ID);

    assertThat(view.ledgerEntries())
        .extracting(PaymentHistoryView.LedgerEntry::entryId)
        .containsExactly(
            UUID.fromString("22222222-2222-2222-2222-222222222222"),
            UUID.fromString("33333333-3333-3333-3333-333333333333"),
            UUID.fromString("11111111-1111-1111-1111-111111111111"));
  }

  @Test
  void groupsNotificationAttemptsAndKeepsTheFinalStatus() {
    NotificationSnapshot sms =
        new NotificationSnapshot(
            NotificationChannel.SMS,
            NotificationStatus.DELIVERED,
            List.of(
                new NotificationAttemptSnapshot(
                    3, NOW.minusSeconds(10), NotificationStatus.DELIVERED),
                new NotificationAttemptSnapshot(
                    1, NOW.minusSeconds(30), NotificationStatus.UNDELIVERED),
                new NotificationAttemptSnapshot(
                    2, NOW.minusSeconds(20), NotificationStatus.UNDELIVERED)));
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            completedTimeline(),
            List.of(),
            List.of(sms)));

    PaymentHistoryView.Notification notification =
        service.search(REFERENCE, SUPPORT_ID).notifications().get(0);

    assertThat(notification.channel()).isEqualTo(NotificationChannel.SMS);
    assertThat(notification.finalStatus()).isEqualTo(NotificationStatus.DELIVERED);
    assertThat(notification.attempts())
        .extracting(PaymentHistoryView.NotificationAttempt::attemptNumber)
        .containsExactly(1, 2, 3);
    assertThat(notification.attempts())
        .extracting(PaymentHistoryView.NotificationAttempt::status)
        .containsExactly(
            NotificationStatus.UNDELIVERED,
            NotificationStatus.UNDELIVERED,
            NotificationStatus.DELIVERED);
  }

  @Test
  void showsUndeliveredWhenAllNotificationAttemptsAndRetriesFail() {
    NotificationSnapshot push =
        new NotificationSnapshot(
            NotificationChannel.PUSH,
            NotificationStatus.UNDELIVERED,
            List.of(
                new NotificationAttemptSnapshot(
                    1, NOW.minusSeconds(40), NotificationStatus.UNDELIVERED),
                new NotificationAttemptSnapshot(
                    2, NOW.minusSeconds(30), NotificationStatus.UNDELIVERED),
                new NotificationAttemptSnapshot(
                    3, NOW.minusSeconds(20), NotificationStatus.UNDELIVERED),
                new NotificationAttemptSnapshot(
                    4, NOW.minusSeconds(10), NotificationStatus.UNDELIVERED)));
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.COMPLETED,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            "ELC-REF-9",
            "01012345678",
            capturedHold(),
            completedTimeline(),
            List.of(),
            List.of(push)));

    PaymentHistoryView.Notification notification =
        service.search(REFERENCE, SUPPORT_ID).notifications().get(0);

    assertThat(notification.finalStatus()).isEqualTo(NotificationStatus.UNDELIVERED);
    assertThat(notification.attempts()).hasSize(4);
  }

  @Test
  void rejectedPaymentHasNoHoldAndKeepsTheRejectionReason() {
    repository.add(
        snapshot(
            REFERENCE,
            PaymentState.REJECTED,
            PaymentInitiator.CUSTOMER_APP,
            null,
            null,
            null,
            null,
            "01012345678",
            null,
            List.of(
                new StateTransitionSnapshot(
                    PaymentState.INITIATED,
                    PaymentState.REJECTED,
                    NOW.minusSeconds(60),
                    "FRAUD_CHECK_CHAIN",
                    "VELOCITY_LIMIT_EXCEEDED")),
            List.of(),
            List.of()));

    PaymentHistoryView view = service.search(REFERENCE, SUPPORT_ID);

    assertThat(view.hold()).isNull();
    assertThat(view.timeline())
        .extracting(TimelineEntry::reason)
        .containsExactly("VELOCITY_LIMIT_EXCEEDED");
    assertThat(view.notifications()).isEmpty();
  }

  @Test
  void mapsTheHoldStatusAndAmount() {
    repository.add(customerSnapshot());

    PaymentHistoryView.Hold hold = service.search(REFERENCE, SUPPORT_ID).hold();

    assertThat(hold.status()).isEqualTo(HoldStatus.CAPTURED);
    assertThat(hold.amount()).isEqualByComparingTo("105.00");
    assertThat(hold.resolvedAt()).isEqualTo(NOW.minusSeconds(20));
  }

  private static PaymentHistorySnapshot customerSnapshot() {
    return snapshot(
        REFERENCE,
        PaymentState.COMPLETED,
        PaymentInitiator.CUSTOMER_APP,
        null,
        null,
        null,
        "ELC-REF-9",
        "01012345678",
        capturedHold(),
        completedTimeline(),
        List.of(),
        List.of());
  }

  private static PaymentHistorySnapshot snapshot(
      String paymentReference,
      PaymentState currentState,
      PaymentInitiator initiator,
      UUID agentId,
      UUID posTerminalId,
      BigDecimal agentCommission,
      String billerReference,
      String customerPhone,
      HoldSnapshot hold,
      List<StateTransitionSnapshot> timeline,
      List<LedgerEntrySnapshot> ledgerEntries,
      List<NotificationSnapshot> notifications) {
    return new PaymentHistorySnapshot(
        paymentReference,
        "ElectroCo",
        new BigDecimal("100.00"),
        new BigDecimal("5.00"),
        new BigDecimal("105.00"),
        currentState,
        NOW.minusSeconds(20),
        initiator,
        NOW.minusSeconds(3600),
        customerPhone,
        billerReference,
        agentId,
        posTerminalId,
        agentCommission,
        hold,
        timeline,
        ledgerEntries,
        notifications);
  }

  private static HoldSnapshot capturedHold() {
    return new HoldSnapshot(
        HoldStatus.CAPTURED, new BigDecimal("105.00"), NOW.minusSeconds(60), NOW.minusSeconds(20));
  }

  private static List<StateTransitionSnapshot> completedTimeline() {
    return List.of(
        new StateTransitionSnapshot(
            PaymentState.INITIATED,
            PaymentState.FUNDS_HELD,
            NOW.minusSeconds(60),
            "CUSTOMER_APP",
            null),
        new StateTransitionSnapshot(
            PaymentState.FUNDS_HELD,
            PaymentState.SENT_TO_BILLER,
            NOW.minusSeconds(40),
            "SYSTEM",
            null),
        new StateTransitionSnapshot(
            PaymentState.SENT_TO_BILLER,
            PaymentState.COMPLETED,
            NOW.minusSeconds(30),
            "BILLER_CALLBACK",
            null));
  }

  private static List<StateTransitionSnapshot> failedTimeline() {
    return List.of(
        new StateTransitionSnapshot(
            PaymentState.INITIATED,
            PaymentState.FUNDS_HELD,
            NOW.minusSeconds(60),
            "AGENT_TERMINAL",
            null),
        new StateTransitionSnapshot(
            PaymentState.FUNDS_HELD,
            PaymentState.SENT_TO_BILLER,
            NOW.minusSeconds(40),
            "SYSTEM",
            null),
        new StateTransitionSnapshot(
            PaymentState.SENT_TO_BILLER,
            PaymentState.FAILED,
            NOW.minusSeconds(30),
            "BILLER_RESPONSE",
            "BILLER_REFUSED"));
  }

  private static final class InMemoryPaymentHistoryRepository implements PaymentHistoryRepository {

    private final Map<String, PaymentHistorySnapshot> snapshots = new HashMap<>();
    private final List<String> queries = new ArrayList<>();

    void add(PaymentHistorySnapshot snapshot) {
      snapshots.put(snapshot.paymentReference().toLowerCase(Locale.ROOT), snapshot);
    }

    List<String> queries() {
      return queries;
    }

    @Override
    public Optional<PaymentHistorySnapshot> findByPaymentReferenceIgnoreCase(
        String paymentReference) {
      queries.add(paymentReference);
      return Optional.ofNullable(snapshots.get(paymentReference.toLowerCase(Locale.ROOT)));
    }
  }

  private record AuditCall(
      String actorId,
      String actorComponent,
      String targetEntityType,
      String targetEntityId,
      String reasonCode,
      String details) {}

  private static final class RecordingAuditLogger implements AuditLogger {

    private final List<AuditCall> calls = new ArrayList<>();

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
      calls.add(
          new AuditCall(
              actorId, actorComponent, targetEntityType, targetEntityId, reasonCode, details));
      return null;
    }
  }
}
