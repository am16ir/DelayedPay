package com.DelayedPay.DelayedPay.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WalletBalanceCalculatorTest {

  private WalletBalanceCalculator calculator;

  @BeforeEach
  void setUp() {
    calculator = new WalletBalanceCalculator();
  }

  @Test
  @DisplayName("Empty ledger and no holds should return 0.00 available and 0.00 held balances")
  void shouldReturnZeroBalancesWhenLedgerAndHoldsAreEmpty() {
    WalletBalance balance = calculator.calculate(List.of(), List.of());

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("0.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("Null ledgerEntries or null paymentHolds should safely default to 0.00")
  void shouldReturnZeroBalancesWhenLedgerOrHoldsAreNull() {
    WalletBalance bothNull = calculator.calculate(null, null);
    WalletBalance nullLedgerOnly =
        calculator.calculate(
            null, List.of(new PaymentHold(HoldStatus.ACTIVE, new BigDecimal("25.00"))));
    WalletBalance nullHoldsOnly =
        calculator.calculate(
            List.of(new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("100.00"))), null);

    assertThat(bothNull.availableBalance()).isEqualTo(new BigDecimal("0.00"));
    assertThat(bothNull.heldBalance()).isEqualTo(new BigDecimal("0.00"));
    assertThat(nullLedgerOnly.availableBalance()).isEqualTo(new BigDecimal("-25.00"));
    assertThat(nullLedgerOnly.heldBalance()).isEqualTo(new BigDecimal("25.00"));
    assertThat(nullHoldsOnly.availableBalance()).isEqualTo(new BigDecimal("100.00"));
    assertThat(nullHoldsOnly.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("Multiple CREDIT entries should sum accurately into available balance")
  void shouldSumMultipleCreditEntriesAccurately() {
    List<LedgerEntry> ledgerEntries =
        List.of(
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("100.25")),
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("250.50")),
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("49.25")));

    WalletBalance balance = calculator.calculate(ledgerEntries, List.of());

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("400.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("CREDIT minus DEBIT entries should compute accurate net available balance")
  void shouldSubtractDebitEntriesFromCreditEntries() {
    List<LedgerEntry> ledgerEntries =
        List.of(
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("1000.00")),
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("250.75")),
            new LedgerEntry(EntryDirection.DEBIT, new BigDecimal("300.25")),
            new LedgerEntry(EntryDirection.DEBIT, new BigDecimal("150.50")));

    WalletBalance balance = calculator.calculate(ledgerEntries, List.of());

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("800.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("ACTIVE holds should reduce available balance and increase held balance")
  void shouldDeductActiveHoldsFromAvailableBalanceAndAddToHeldBalance() {
    List<LedgerEntry> ledgerEntries =
        List.of(
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("1000.00")),
            new LedgerEntry(EntryDirection.DEBIT, new BigDecimal("200.00")));
    List<PaymentHold> paymentHolds =
        List.of(
            new PaymentHold(HoldStatus.ACTIVE, new BigDecimal("150.00")),
            new PaymentHold(HoldStatus.ACTIVE, new BigDecimal("50.25")));

    WalletBalance balance = calculator.calculate(ledgerEntries, paymentHolds);

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("599.75"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("200.25"));
  }

  @Test
  @DisplayName("CAPTURED and RELEASED holds should be ignored in available and held balances")
  void shouldIgnoreCapturedAndReleasedHoldsInHoldCalculations() {
    List<LedgerEntry> ledgerEntries =
        List.of(
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("1000.00")),
            new LedgerEntry(EntryDirection.DEBIT, new BigDecimal("300.00")));
    List<PaymentHold> paymentHolds =
        List.of(
            new PaymentHold(HoldStatus.ACTIVE, new BigDecimal("100.00")),
            new PaymentHold(HoldStatus.CAPTURED, new BigDecimal("300.00")),
            new PaymentHold(HoldStatus.RELEASED, new BigDecimal("150.00")));

    WalletBalance balance = calculator.calculate(ledgerEntries, paymentHolds);

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("600.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("100.00"));
  }

  @Test
  @DisplayName("Calculated balances should normalize scale to 2 decimal places using HALF_UP")
  void shouldNormalizeBalancesToScaleTwoUsingHalfUpRounding() {
    List<LedgerEntry> ledgerEntries =
        List.of(
            new LedgerEntry(EntryDirection.CREDIT, new BigDecimal("100.005")),
            new LedgerEntry(EntryDirection.DEBIT, new BigDecimal("20.004")));
    List<PaymentHold> paymentHolds =
        List.of(new PaymentHold(HoldStatus.ACTIVE, new BigDecimal("10.005")));

    WalletBalance balance = calculator.calculate(ledgerEntries, paymentHolds);

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("70.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("10.01"));
  }

  @Test
  @DisplayName("WalletBalance record should reject null availableBalance or heldBalance")
  void shouldRejectNullArgumentsInWalletBalance() {
    assertThatThrownBy(() -> new WalletBalance(null, BigDecimal.ZERO))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("availableBalance must not be null");

    assertThatThrownBy(() -> new WalletBalance(BigDecimal.ZERO, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("heldBalance must not be null");
  }

  @Test
  @DisplayName("LedgerEntry full constructor and getters should preserve all field values")
  void shouldPreserveAllFieldsInLedgerEntry() {
    UUID entryId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID transactionId = UUID.randomUUID();
    UUID reversalOfEntryId = UUID.randomUUID();
    String type = "REVERSAL";
    EntryDirection direction = EntryDirection.CREDIT;
    BigDecimal amount = new BigDecimal("325.50");
    Instant createdAt = Instant.parse("2026-12-11T20:00:00Z");

    LedgerEntry entry =
        new LedgerEntry(
            entryId,
            accountId,
            transactionId,
            reversalOfEntryId,
            type,
            direction,
            amount,
            createdAt);

    assertThat(entry.getEntryId()).isEqualTo(entryId);
    assertThat(entry.getAccountId()).isEqualTo(accountId);
    assertThat(entry.getTransactionId()).isEqualTo(transactionId);
    assertThat(entry.getReversalOfEntryId()).isEqualTo(reversalOfEntryId);
    assertThat(entry.getType()).isEqualTo(type);
    assertThat(entry.getDirection()).isEqualTo(direction);
    assertThat(entry.getAmount()).isEqualTo(amount);
    assertThat(entry.getCreatedAt()).isEqualTo(createdAt);
  }

  @Test
  @DisplayName("PaymentHold full constructor and getters should preserve all field values")
  void shouldPreserveAllFieldsInPaymentHold() {
    UUID holdId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID billPaymentTransactionId = UUID.randomUUID();
    BigDecimal amount = new BigDecimal("180.75");
    HoldStatus status = HoldStatus.CAPTURED;
    Instant createdAt = Instant.parse("2026-12-11T19:30:00Z");
    Instant resolvedAt = Instant.parse("2026-12-11T19:31:00Z");

    PaymentHold hold =
        new PaymentHold(
            holdId, accountId, billPaymentTransactionId, amount, status, createdAt, resolvedAt);

    assertThat(hold.getHoldId()).isEqualTo(holdId);
    assertThat(hold.getAccountId()).isEqualTo(accountId);
    assertThat(hold.getBillPaymentTransactionId()).isEqualTo(billPaymentTransactionId);
    assertThat(hold.getAmount()).isEqualTo(amount);
    assertThat(hold.getStatus()).isEqualTo(status);
    assertThat(hold.getCreatedAt()).isEqualTo(createdAt);
    assertThat(hold.getResolvedAt()).isEqualTo(resolvedAt);
  }
}
