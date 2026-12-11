package com.DelayedPay.DelayedPay.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FeeServiceTest {

    private FeeConfig configWithPromo(String billerCode, LocalDate start, LocalDate end) {
        return new FeeConfig(
                new BigDecimal("2.50"),
                new BigDecimal("0.015"),
                new BigDecimal("1.00"),
                new BigDecimal("200.00"),
                new BigDecimal("2.00"),
                new BigDecimal("4.00"),
                billerCode,
                start,
                end,
                new BigDecimal("0.40"));
    }

    @Test
    void feeIsZeroOnLastDayOfPromo() {
        FeeService service =
                new FeeService(
                        configWithPromo("TOPUPNET", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));

        BigDecimal fee =
                service.calculateFee("TOPUPNET", new BigDecimal("200.00"), LocalDate.of(2026, 12, 31));

        assertEquals(new BigDecimal("0.00"), fee);
    }
}