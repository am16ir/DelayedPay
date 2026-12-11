package com.DelayedPay.DelayedPay.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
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
}
