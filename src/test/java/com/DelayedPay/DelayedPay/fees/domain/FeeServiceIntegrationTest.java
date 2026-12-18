package com.DelayedPay.DelayedPay.fees.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class FeeServiceIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Autowired private FeeService feeService;

    @Test
    void electroCoAndAquaCoUseFixedFee() {
        assertEquals(
                new BigDecimal("2.50"), feeService.calculateFee("ELECTROCO", new BigDecimal("350.00"), TODAY));
        assertEquals(
                new BigDecimal("2.50"), feeService.calculateFee("AQUACO", new BigDecimal("100.00"), TODAY));
    }

    @Test
    void topUpNetUsesPercentageWithMinimumAndHalfUpRounding() {
        assertEquals(
                new BigDecimal("3.00"), feeService.calculateFee("TOPUPNET", new BigDecimal("200.00"), TODAY));
        assertEquals(
                new BigDecimal("1.00"), feeService.calculateFee("TOPUPNET", new BigDecimal("10.00"), TODAY));
        assertEquals(
                new BigDecimal("1.13"), feeService.calculateFee("TOPUPNET", new BigDecimal("75.00"), TODAY));
    }

    @Test
    void netCoUsesTieredFee() {
        assertEquals(
                new BigDecimal("2.00"), feeService.calculateFee("NETCO", new BigDecimal("200.00"), TODAY));
        assertEquals(
                new BigDecimal("4.00"), feeService.calculateFee("NETCO", new BigDecimal("200.01"), TODAY));
    }

    @Test
    void agentCommissionIsFortyPercentOfFee() {
        assertEquals(new BigDecimal("1.00"), feeService.calculateCommission(new BigDecimal("2.50")));
        assertEquals(new BigDecimal("1.80"), feeService.calculateCommission(new BigDecimal("4.50")));
    }

    @Test
    void unknownBillerIsRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> feeService.calculateFee("NOPE", new BigDecimal("100.00"), TODAY));
    }
}