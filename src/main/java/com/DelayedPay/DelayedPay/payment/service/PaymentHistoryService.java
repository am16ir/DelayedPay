package com.DelayedPay.DelayedPay.payment.service;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentReferenceException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.HoldSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.LedgerEntrySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationAttemptSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.StateTransitionSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Header;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Hold;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.LedgerEntry;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Notification;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.NotificationAttempt;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.TimelineEntry;
import com.DelayedPay.DelayedPay.payment.domain.PaymentInitiator;
import com.DelayedPay.DelayedPay.payment.domain.PaymentNotFoundException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.repository.PaymentHistoryRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentHistoryService {

  public static final String ACTOR_COMPONENT = "PaymentHistoryService";
  public static final String TARGET_ENTITY_TYPE = "BILL_PAYMENT";
  public static final String SEARCH_FOUND = "PAYMENT_SEARCH_FOUND";
  public static final String SEARCH_NOT_FOUND = "PAYMENT_SEARCH_NOT_FOUND";
  public static final String SEARCH_FORBIDDEN = "PAYMENT_SEARCH_FORBIDDEN";

  private static final Pattern PAYMENT_REFERENCE_PATTERN =
      Pattern.compile("\\APAY-\\d{4}-\\d{4}\\z", Pattern.CASE_INSENSITIVE);
  private static final String NOT_AVAILABLE = "Not available";
  private static final String NOT_CREDITED = "Not credited";
  private static final String MASK = "****";

  private final PaymentHistoryRepository paymentHistoryRepository;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public PaymentHistoryService(
      PaymentHistoryRepository paymentHistoryRepository, AuditLogger auditLogger, Clock clock) {
    this.paymentHistoryRepository = paymentHistoryRepository;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional(noRollbackFor = PaymentNotFoundException.class)
  public PaymentHistoryView search(String paymentReference, UUID supportUserId) {
    Objects.requireNonNull(supportUserId, "supportUserId must not be null");
    String normalizedReference = normalizeReference(paymentReference);

    Optional<PaymentHistorySnapshot> snapshot =
        paymentHistoryRepository.findByPaymentReferenceIgnoreCase(normalizedReference);
    if (snapshot.isEmpty()) {
      auditSearch(
          supportUserId,
          normalizedReference,
          SEARCH_NOT_FOUND,
          "Payment search not found for reference=" + normalizedReference + " result=NOT_FOUND");
      throw new PaymentNotFoundException(normalizedReference);
    }

    PaymentHistorySnapshot payment = snapshot.get();
    PaymentHistoryView view = toView(payment);
    auditSearch(
        supportUserId,
        payment.paymentReference(),
        SEARCH_FOUND,
        "Payment search found for reference=" + payment.paymentReference() + " result=FOUND");
    return view;
  }

  private void auditSearch(
      UUID supportUserId, String reference, String reasonCode, String details) {
    auditLogger.record(
        supportUserId.toString(),
        ACTOR_COMPONENT,
        TARGET_ENTITY_TYPE,
        reference,
        reasonCode,
        details);
  }

  private static String normalizeReference(String paymentReference) {
    if (paymentReference == null) {
      throw new InvalidPaymentReferenceException("Invalid payment reference: ");
    }
    String trimmed = paymentReference.trim();
    if (!PAYMENT_REFERENCE_PATTERN.matcher(trimmed).matches()) {
      throw new InvalidPaymentReferenceException("Invalid payment reference: " + trimmed);
    }
    return trimmed;
  }

  private PaymentHistoryView toView(PaymentHistorySnapshot snapshot) {
    return new PaymentHistoryView(
        toHeader(snapshot, Instant.now(clock)),
        toHold(snapshot.hold()),
        toTimeline(emptyIfNull(snapshot.timeline())),
        toLedgerEntries(emptyIfNull(snapshot.ledgerEntries())),
        toNotifications(emptyIfNull(snapshot.notifications())));
  }

  private static <T> List<T> emptyIfNull(List<T> values) {
    return values == null ? List.of() : values;
  }

  private static List<TimelineEntry> toTimeline(List<StateTransitionSnapshot> timeline) {
    return timeline.stream()
        .sorted(
            Comparator.comparing(
                StateTransitionSnapshot::occurredAt,
                Comparator.nullsLast(Comparator.naturalOrder())))
        .map(PaymentHistoryService::toTimelineEntry)
        .toList();
  }

  private static List<LedgerEntry> toLedgerEntries(List<LedgerEntrySnapshot> ledgerEntries) {
    return ledgerEntries.stream()
        .sorted(
            Comparator.comparing(
                LedgerEntrySnapshot::createdAt, Comparator.nullsLast(Comparator.naturalOrder())))
        .map(PaymentHistoryService::toLedgerEntry)
        .toList();
  }

  private static List<Notification> toNotifications(List<NotificationSnapshot> notifications) {
    return notifications.stream().map(PaymentHistoryService::toNotification).toList();
  }

  private static Header toHeader(PaymentHistorySnapshot snapshot, Instant asOf) {
    return new Header(
        snapshot.paymentReference(),
        snapshot.billerName(),
        snapshot.principalAmount(),
        snapshot.feeAmount(),
        snapshot.totalAmount(),
        snapshot.currentState(),
        asOf,
        snapshot.initiator(),
        snapshot.createdAt(),
        maskPhone(snapshot.customerPhone()),
        displayBillerReference(snapshot.billerReference()),
        agentId(snapshot),
        posTerminalId(snapshot),
        agentCommission(snapshot));
  }

  private static UUID agentId(PaymentHistorySnapshot snapshot) {
    return isAgentInitiated(snapshot) ? snapshot.agentId() : null;
  }

  private static UUID posTerminalId(PaymentHistorySnapshot snapshot) {
    return isAgentInitiated(snapshot) ? snapshot.posTerminalId() : null;
  }

  private static String agentCommission(PaymentHistorySnapshot snapshot) {
    if (!isAgentInitiated(snapshot)) {
      return null;
    }
    return snapshot.currentState() == PaymentState.COMPLETED
        ? formatAmount(snapshot.agentCommission())
        : NOT_CREDITED;
  }

  private static boolean isAgentInitiated(PaymentHistorySnapshot snapshot) {
    return snapshot.initiator() == PaymentInitiator.AGENT_TERMINAL;
  }

  private static String displayBillerReference(String billerReference) {
    return billerReference == null || billerReference.isBlank() ? NOT_AVAILABLE : billerReference;
  }

  private static Hold toHold(HoldSnapshot hold) {
    if (hold == null) {
      return null;
    }
    return new Hold(hold.status(), hold.amount(), hold.createdAt(), hold.resolvedAt());
  }

  private static TimelineEntry toTimelineEntry(StateTransitionSnapshot transition) {
    return new TimelineEntry(
        transition.fromState(),
        transition.toState(),
        transition.occurredAt(),
        transition.trigger(),
        transition.reason());
  }

  private static LedgerEntry toLedgerEntry(LedgerEntrySnapshot entry) {
    return new LedgerEntry(
        entry.entryId(),
        entry.type(),
        entry.direction(),
        entry.amount(),
        entry.targetAccountId(),
        entry.createdAt());
  }

  private static Notification toNotification(NotificationSnapshot notification) {
    return new Notification(
        notification.channel(),
        notification.finalStatus(),
        toNotificationAttempts(emptyIfNull(notification.attempts())));
  }

  private static List<NotificationAttempt> toNotificationAttempts(
      List<NotificationAttemptSnapshot> attempts) {
    return attempts.stream()
        .sorted(Comparator.comparingInt(NotificationAttemptSnapshot::attemptNumber))
        .map(PaymentHistoryService::toNotificationAttempt)
        .toList();
  }

  private static NotificationAttempt toNotificationAttempt(NotificationAttemptSnapshot attempt) {
    return new NotificationAttempt(attempt.attemptNumber(), attempt.occurredAt(), attempt.status());
  }

  private static String formatAmount(BigDecimal amount) {
    return (amount == null ? BigDecimal.ZERO : amount)
        .setScale(2, RoundingMode.HALF_UP)
        .toPlainString();
  }

  private static String maskPhone(String phone) {
    if (phone == null || phone.isBlank()) {
      return null;
    }
    String trimmed = phone.trim();
    if (trimmed.length() <= 7) {
      return MASK;
    }
    return trimmed.substring(0, 3) + MASK + trimmed.substring(trimmed.length() - 4);
  }
}
