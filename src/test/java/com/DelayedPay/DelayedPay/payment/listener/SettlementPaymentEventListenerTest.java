package com.DelayedPay.DelayedPay.payment.listener;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.DelayedPay.DelayedPay.payment.retry.service.UnknownPaymentRetryService;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SettlementPaymentEventListenerTest {

  private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 17);
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-18T00:05:00Z");

  @Test
  void confirmedEventDelegatesToConfirmFromSettlement() {
    UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
    SettlementPaymentEventListener listener = new SettlementPaymentEventListener(retryService);

    listener.onSettlementPaymentConfirmed(
        new SettlementPaymentConfirmedEvent(
            "PAY-1", "ELECTROCO", "ELC-1", SETTLEMENT_DATE, OCCURRED_AT));

    verify(retryService).confirmFromSettlement("PAY-1", "ELC-1");
  }

  @Test
  void failedEventDelegatesToFailFromSettlement() {
    UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
    SettlementPaymentEventListener listener = new SettlementPaymentEventListener(retryService);

    listener.onSettlementPaymentFailed(
        new SettlementPaymentFailedEvent(
            "PAY-2",
            "ELECTROCO",
            "Marked FAILED in settlement file",
            SETTLEMENT_DATE,
            OCCURRED_AT));

    verify(retryService).failFromSettlement("PAY-2", "Marked FAILED in settlement file");
  }

  @Test
  void nullOrBlankReferenceEventsAreIgnoredSafely() {
    UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
    SettlementPaymentEventListener listener = new SettlementPaymentEventListener(retryService);

    listener.onSettlementPaymentConfirmed(null);
    listener.onSettlementPaymentConfirmed(
        new SettlementPaymentConfirmedEvent(
            "  ", "ELECTROCO", "ELC-1", SETTLEMENT_DATE, OCCURRED_AT));
    listener.onSettlementPaymentFailed(null);
    listener.onSettlementPaymentFailed(
        new SettlementPaymentFailedEvent(
            null, "ELECTROCO", "reason", SETTLEMENT_DATE, OCCURRED_AT));

    verifyNoInteractions(retryService);
  }
}
