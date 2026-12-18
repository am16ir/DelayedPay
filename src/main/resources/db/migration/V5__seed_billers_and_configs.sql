-- Billers (codes are uppercase to match FeeService / catalog lookups)
INSERT INTO billers (biller_id, code, name, category, api_version, is_active, fee_type) VALUES
                                                                                            ('44444444-4444-4444-4444-444444444401', 'ELECTROCO', 'ElectroCo', 'ELECTRICITY', 'v1', TRUE, 'FIXED'),
                                                                                            ('44444444-4444-4444-4444-444444444402', 'AQUACO',    'AquaCo',    'WATER',       'v1', TRUE, 'FIXED'),
                                                                                            ('44444444-4444-4444-4444-444444444403', 'TOPUPNET',  'TopUpNet',  'MOBILE',      'v1', TRUE, 'PERCENTAGE'),
                                                                                            ('44444444-4444-4444-4444-444444444404', 'NETCO',     'NetCo',     'INTERNET',    'v1', TRUE, 'TIERED');

-- Fee rules (percentage_rate is a fraction: 0.015 = 1.5%)
INSERT INTO fee_configs (fee_config_id, fixed_fee, percentage_rate, min_percentage_fee,
                         tier_threshold, low_tier_fee, high_tier_fee,
                         promo_biller_code, promo_start, promo_end, commission_rate)
VALUES ('55555555-5555-5555-5555-555555555501', 2.50, 0.015, 1.00,
        200.00, 2.00, 4.00, NULL, NULL, NULL, 0.40);

-- Payment limits
INSERT INTO limit_configs (limit_config_id, min_single_payment, max_single_payment,
                           basic_daily_limit, verified_daily_limit, terminal_daily_limit)
VALUES ('66666666-6666-6666-6666-666666666601', 5.00, 10000.00, 5000.00, 30000.00, 30000.00);

-- Velocity rule: more than 5 attempts in 60 s blocks for 10 min
INSERT INTO velocity_configs (velocity_config_id, max_attempts, window_seconds, block_minutes)
VALUES ('77777777-7777-7777-7777-777777777701', 5, 60, 10);