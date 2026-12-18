package com.DelayedPay.DelayedPay.fees.domain;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;


@Component
public class JdbcFeeConfigProvider implements FeeConfigProvider {

    private static final String SQL =
            """
            SELECT fixed_fee, percentage_rate, min_percentage_fee, tier_threshold,
                   low_tier_fee, high_tier_fee, promo_biller_code, promo_start,
                   promo_end, commission_rate
            FROM fee_configs
            ORDER BY updated_at DESC
            LIMIT 1
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcFeeConfigProvider(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public FeeConfig current() {
        List<FeeConfig> rows =
                jdbcTemplate.query(
                        SQL,
                        (rs, rowNum) ->
                                new FeeConfig(
                                        rs.getBigDecimal("fixed_fee"),
                                        rs.getBigDecimal("percentage_rate"),
                                        rs.getBigDecimal("min_percentage_fee"),
                                        rs.getBigDecimal("tier_threshold"),
                                        rs.getBigDecimal("low_tier_fee"),
                                        rs.getBigDecimal("high_tier_fee"),
                                        rs.getString("promo_biller_code"),
                                        toLocalDate(rs.getDate("promo_start")),
                                        toLocalDate(rs.getDate("promo_end")),
                                        rs.getBigDecimal("commission_rate")));

        if (rows.isEmpty()) {
            throw new IllegalStateException("No fee configuration found in fee_configs");
        }
        return rows.get(0);
    }

    private static LocalDate toLocalDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}