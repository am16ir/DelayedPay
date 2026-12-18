package com.DelayedPay.DelayedPay.fees.domain;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcBillerFeeTypeLookup implements BillerFeeTypeLookup {

    private final JdbcTemplate jdbcTemplate;

    public JdbcBillerFeeTypeLookup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public FeeType feeTypeOf(String billerCode) {
        List<String> rows =
                jdbcTemplate.query(
                        "SELECT fee_type FROM billers WHERE code = ?",
                        (rs, rowNum) -> rs.getString("fee_type"),
                        billerCode);

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Unknown biller: " + billerCode);
        }
        return FeeType.valueOf(rows.get(0));
    }
}