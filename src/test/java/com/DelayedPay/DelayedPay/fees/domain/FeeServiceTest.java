package com.DelayedPay.DelayedPay.fees.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FeeServiceTest {

  private static final LocalDate PROMO_START = LocalDate.of(2026, 12, 1);
  private static final LocalDate PROMO_END = LocalDate.of(2026, 12, 31);
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

  // Fake for the DB lookup: same mapping the real billers table will hold.
  private static final BillerFeeTypeLookup FEE_TYPES =
      code ->
          switch (code) {
            case "ELECTROCO", "AQUACO" -> FeeType.FIXED;
            case "TOPUPNET" -> FeeType.PERCENTAGE;
            case "NETCO" -> FeeType.TIERED;
            default -> throw new IllegalArgumentException("Unknown biller: " + code);
          };

  private FeeConfig configWithPromo(String billerCode, LocalDate start, LocalDate end) {
    return new FeeConfig(
        new BigDecimal("2.50"), // fixedFee
        new BigDecimal("0.015"), // percentageRate
        new BigDecimal("1.00"), // minPercentageFee
        new BigDecimal("200.00"), // tierThreshold
        new BigDecimal("2.00"), // lowTierFee
        new BigDecimal("4.00"), // highTierFee
        billerCode,
        start,
        end,
        new BigDecimal("0.40")); // commissionRate
  }

  private FeeService serviceWith(FeeConfig config) {
    return new FeeService(() -> config, FEE_TYPES);
  }

  private FeeService noPromoService() {
    return serviceWith(configWithPromo(null, null, null));
  }

  private FeeService topUpNetPromoService() {
    return serviceWith(configWithPromo("TOPUPNET", PROMO_START, PROMO_END));
  }

  // ---------- normal fees, no promo ----------

  @Test
  void electroCoPaysFixedFee() {
    assertEquals(
        new BigDecimal("2.50"),
        noPromoService().calculateFee("ELECTROCO", new BigDecimal("350.00"), TODAY));
  }

  @Test
  void aquaCoPaysFixedFee() {
    assertEquals(
        new BigDecimal("2.50"),
        noPromoService().calculateFee("AQUACO", new BigDecimal("120.00"), TODAY));
  }

  @Test
  void topUpNetPaysPercentageFee() {
    // 75.00 * 1.5% = 1.125 -> 1.13
    assertEquals(
        new BigDecimal("1.13"),
        noPromoService().calculateFee("TOPUPNET", new BigDecimal("75.00"), TODAY));
  }

  @Test
  void netCoPaysTieredFee() {
    assertEquals(
        new BigDecimal("4.00"),
        noPromoService().calculateFee("NETCO", new BigDecimal("250.00"), TODAY));
  }

  @Test
  void unknownBillerIsRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> noPromoService().calculateFee("NOPE", new BigDecimal("100.00"), TODAY));
  }

  // ---------- promo period ----------

  @Test
  void feeIsZeroOnFirstDayOfPromo() {
    assertEquals(
        new BigDecimal("0.00"),
        topUpNetPromoService().calculateFee("TOPUPNET", new BigDecimal("200.00"), PROMO_START));
  }

  @Test
  void feeIsZeroOnLastDayOfPromo() {
    assertEquals(
        new BigDecimal("0.00"),
        topUpNetPromoService().calculateFee("TOPUPNET", new BigDecimal("200.00"), PROMO_END));
  }

  @Test
  void normalFeeApplies_dayBeforePromoStarts() {
    assertEquals(
        new BigDecimal("3.00"),
        topUpNetPromoService()
            .calculateFee("TOPUPNET", new BigDecimal("200.00"), PROMO_START.minusDays(1)));
  }

  @Test
  void normalFeeApplies_dayAfterPromoEnds() {
    assertEquals(
        new BigDecimal("3.00"),
        topUpNetPromoService()
            .calculateFee("TOPUPNET", new BigDecimal("200.00"), PROMO_END.plusDays(1)));
  }

  @Test
  void otherBillersPayNormalFeeDuringPromo() {
    assertEquals(
        new BigDecimal("2.50"),
        topUpNetPromoService().calculateFee("ELECTROCO", new BigDecimal("350.00"), TODAY));
  }

  @Test
  void nullPromoDatesMeanNoPromo() {
    FeeService service = serviceWith(configWithPromo("TOPUPNET", null, null));

    assertEquals(
        new BigDecimal("3.00"), service.calculateFee("TOPUPNET", new BigDecimal("200.00"), TODAY));
  }

  @Test
  void commissionUsesTheLatestConfigRate() {
    java.util.concurrent.atomic.AtomicReference<FeeConfig> current =
        new java.util.concurrent.atomic.AtomicReference<>(configWithPromo(null, null, null));
    FeeService service = new FeeService(current::get, FEE_TYPES);

    assertEquals(new BigDecimal("1.00"), service.calculateCommission(new BigDecimal("2.50")));

    // admin changes the rate from 0.40 to 0.50 while the app is running
    FeeConfig old = current.get();
    current.set(
        new FeeConfig(
            old.fixedFee(),
            old.percentageRate(),
            old.minPercentageFee(),
            old.tierThreshold(),
            old.lowTierFee(),
            old.highTierFee(),
            old.promoBillerCode(),
            old.promoStart(),
            old.promoEnd(),
            new BigDecimal("0.50")));

    assertEquals(new BigDecimal("1.25"), service.calculateCommission(new BigDecimal("2.50")));
  }
}
