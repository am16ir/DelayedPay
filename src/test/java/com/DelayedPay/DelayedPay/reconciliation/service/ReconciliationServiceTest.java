package com.DelayedPay.DelayedPay.reconciliation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ReconciliationServiceTest {

    

          private static final String BILLER = "ELECTROCO";
        private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 17);
        private static final Instant FIXED_NOW = Instant.parse("2026-12-18T00:05:00Z");

        private PayLinkPaymentLookup paymentLookup;
        private ApplicationEventPublisher eventPublisher;
        private ReconciliationService service;

        @BeforeEach
        void setUp() {
            paymentLookup = mock(PayLinkPaymentLookup.class);
            eventPublisher = mock(ApplicationEventPublisher.class);
            Clock clock = Clock.fixed(FIXED_NOW, ZoneId.of("Africa/Cairo"));
            service = new ReconciliationService(paymentLookup, eventPublisher, clock);
        }

        @Test
        void matchedCompletedPayment_normalizesBillerAndPublishesNoEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-1", BILLER, PaymentState.COMPLETED, new BigDecimal("150.00"))));

            List<SettlementRecord> settlement
                    = List.of(new SettlementRecord("PAY-1", "ELC-1", new BigDecimal("150.0"), " settled "));

            ReconciliationReport report = service.reconcile("  electroco ", SETTLEMENT_DATE, settlement);

            assertEquals(BILLER, report.billerCode());
            assertEquals(1, report.matchedCount());
            assertTrue(report.discrepancies().isEmpty());
            assertEquals(FIXED_NOW, report.generatedAt());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void unknownPaymentSettledWithMatchingAmount_publishesConfirmedEvent() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-UNK-1", BILLER, PaymentState.UNKNOWN, new BigDecimal("200.00"))));

            List<SettlementRecord> settlement
                    = List.of(new SettlementRecord("PAY-UNK-1", "ELC-200", new BigDecimal("200.00"), "SETTLED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(1, report.resolvedCompletedCount());
            assertEquals(0, report.resolvedFailedCount());
            assertTrue(report.discrepancies().isEmpty());
            verify(eventPublisher)
                    .publishEvent(
                            new SettlementPaymentConfirmedEvent(
                                    "PAY-UNK-1", BILLER, "ELC-200", SETTLEMENT_DATE, FIXED_NOW));
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void unknownPaymentSettledWithMismatchedAmount_publishesDiscrepancyOnly() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-UNK-2", BILLER, PaymentState.UNKNOWN, new BigDecimal("200.00"))));

            List<SettlementRecord> settlement
                    = List.of(new SettlementRecord("PAY-UNK-2", "ELC-2", new BigDecimal("250.00"), "SETTLED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            ReconciliationDiscrepancy expected
                    = new ReconciliationDiscrepancy(
                            "PAY-UNK-2",
                            DiscrepancyType.AMOUNT_MISMATCH,
                            PaymentState.UNKNOWN,
                            new BigDecimal("200.00"),
                            new BigDecimal("250.00"),
                            "ELC-2");
            assertEquals(0, report.resolvedCompletedCount());
            assertEquals(0, report.resolvedFailedCount());
            assertEquals(List.of(expected), report.discrepancies());
            verify(eventPublisher)
                    .publishEvent(
                            new ReconciliationDiscrepancyDetectedEvent(BILLER, SETTLEMENT_DATE, expected, FIXED_NOW));
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void unknownPaymentFailedOrMissing_publishesFailedEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-UNK-FAIL", BILLER, PaymentState.UNKNOWN, new BigDecimal("100.00")),
                                    new PayLinkPaymentRecord(
                                            "PAY-UNK-MISS", BILLER, PaymentState.UNKNOWN, new BigDecimal("75.00"))));

            List<SettlementRecord> settlement
                    = List.of(
                            new SettlementRecord("PAY-UNK-FAIL", "ELC-F", new BigDecimal("100.00"), "FAILED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(0, report.resolvedCompletedCount());
            assertEquals(2, report.resolvedFailedCount());
            assertTrue(report.discrepancies().isEmpty());
            verify(eventPublisher)
                    .publishEvent(
                            new SettlementPaymentFailedEvent(
                                    "PAY-UNK-FAIL",
                                    BILLER,
                                    "Marked FAILED in settlement file for 2026-12-17",
                                    SETTLEMENT_DATE,
                                    FIXED_NOW));
            verify(eventPublisher)
                    .publishEvent(
                            new SettlementPaymentFailedEvent(
                                    "PAY-UNK-MISS",
                                    BILLER,
                                    "Missing from settlement file for 2026-12-17",
                                    SETTLEMENT_DATE,
                                    FIXED_NOW));
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void settledAtBillerWhenFailedRefundedOrRejected_publishesDiscrepancyEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-F", BILLER, PaymentState.FAILED, new BigDecimal("50.00")),
                                    new PayLinkPaymentRecord(
                                            "PAY-R", BILLER, PaymentState.REFUNDED, new BigDecimal("60.00")),
                                    new PayLinkPaymentRecord(
                                            "PAY-J", BILLER, PaymentState.REJECTED, new BigDecimal("70.00"))));

            List<SettlementRecord> settlement
                    = List.of(
                            new SettlementRecord("PAY-F", "ELC-F", new BigDecimal("50.00"), "SETTLED"),
                            new SettlementRecord("PAY-R", "ELC-R", new BigDecimal("60.00"), "SETTLED"),
                            new SettlementRecord("PAY-J", "ELC-J", new BigDecimal("70.00"), "SETTLED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(3, report.discrepancies().size());
            for (ReconciliationDiscrepancy d : report.discrepancies()) {
                assertEquals(DiscrepancyType.SETTLED_AT_BILLER_FAILED_AT_PAYLINK, d.type());
                verify(eventPublisher)
                        .publishEvent(
                                new ReconciliationDiscrepancyDetectedEvent(BILLER, SETTLEMENT_DATE, d, FIXED_NOW));
            }
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void completedMissingOrFailedAtBiller_publishesDiscrepancyEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-MISS", BILLER, PaymentState.COMPLETED, new BigDecimal("120.5")),
                                    new PayLinkPaymentRecord(
                                            "PAY-CONFLICT", BILLER, PaymentState.COMPLETED, new BigDecimal("80.00"))));

            List<SettlementRecord> settlement
                    = List.of(
                            new SettlementRecord(
                                    "PAY-CONFLICT", "ELC-CONFLICT", new BigDecimal("80.00"), "FAILED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(2, report.discrepancies().size());
            assertEquals(DiscrepancyType.MISSING_IN_SETTLEMENT, report.discrepancies().get(0).type());
            assertEquals(
                    DiscrepancyType.FAILED_AT_BILLER_COMPLETED_AT_PAYLINK,
                    report.discrepancies().get(1).type());
            for (ReconciliationDiscrepancy d : report.discrepancies()) {
                verify(eventPublisher)
                        .publishEvent(
                                new ReconciliationDiscrepancyDetectedEvent(BILLER, SETTLEMENT_DATE, d, FIXED_NOW));
            }
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void missingInPayLinkAndUnexpectedState_publishOnlySettledDiscrepancies() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-SENT", BILLER, PaymentState.SENT_TO_BILLER, new BigDecimal("50.00")),
                                    new PayLinkPaymentRecord(
                                            "PAY-BOTH-FAILED", BILLER, PaymentState.FAILED, new BigDecimal("30.00"))));

            List<SettlementRecord> settlement
                    = List.of(
                            new SettlementRecord("PAY-SENT", "ELC-SENT", new BigDecimal("50.00"), "SETTLED"),
                            new SettlementRecord("PAY-BOTH-FAILED", "ELC-BF", new BigDecimal("30.00"), "FAILED"),
                            new SettlementRecord("PAY-EXT-SETTLED", "ELC-99", new BigDecimal("99"), "SETTLED"),
                            new SettlementRecord("PAY-EXT-FAILED", "ELC-EXF", new BigDecimal("40.00"), "FAILED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(2, report.discrepancies().size());
            assertEquals(DiscrepancyType.UNEXPECTED_PAYLINK_STATE, report.discrepancies().get(0).type());
            assertEquals(DiscrepancyType.MISSING_IN_PAYLINK, report.discrepancies().get(1).type());
            for (ReconciliationDiscrepancy d : report.discrepancies()) {
                verify(eventPublisher)
                        .publishEvent(
                                new ReconciliationDiscrepancyDetectedEvent(BILLER, SETTLEMENT_DATE, d, FIXED_NOW));
            }
            verifyNoMoreInteractions(eventPublisher);
        }

        @Test
        void referencesWithWhitespace_matchAfterTrimWithoutEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "  PAY-1  ", BILLER, PaymentState.COMPLETED, new BigDecimal("100.00"))));

            List<SettlementRecord> settlement
                    = List.of(new SettlementRecord(" PAY-1 ", "ELC-1", new BigDecimal("100.00"), "SETTLED"));

            ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

            assertEquals(1, report.matchedCount());
            assertTrue(report.discrepancies().isEmpty());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void invalidRecordAfterValidUnknown_throwsWithoutPublishingAnyEvents() {
            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
                    .thenReturn(
                            List.of(
                                    new PayLinkPaymentRecord(
                                            "PAY-UNK-1", BILLER, PaymentState.UNKNOWN, new BigDecimal("200.00")),
                                    new PayLinkPaymentRecord(
                                            "   ", BILLER, PaymentState.COMPLETED, new BigDecimal("10.00"))));

            List<SettlementRecord> settlement
                    = List.of(new SettlementRecord("PAY-UNK-1", "ELC-1", new BigDecimal("200.00"), "SETTLED"));

            assertThrows(
                    IllegalStateException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, settlement));
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void invalidInputsAndLookupErrors_throwWithoutPublishingAnyEvents() {
            assertThrows(
                    IllegalArgumentException.class, () -> service.reconcile(" ", SETTLEMENT_DATE, List.of()));
            assertThrows(IllegalArgumentException.class, () -> service.reconcile(BILLER, null, List.of()));
            assertThrows(
                    IllegalArgumentException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, null));

            List<SettlementRecord> duplicateRefs
                    = List.of(
                            new SettlementRecord("PAY-1", "ELC-1", new BigDecimal("10.00"), "SETTLED"),
                            new SettlementRecord(" PAY-1 ", "ELC-2", new BigDecimal("10.00"), "SETTLED"));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.reconcile(BILLER, SETTLEMENT_DATE, duplicateRefs));

            when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE)).thenReturn(null);
            assertThrows(
                    IllegalStateException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, List.of()));

            verifyNoInteractions(eventPublisher);
        }
    }