-- V2__seed_data.sql
-- Idempotent bootstrap seed data for default Admin (EMP-ADMIN-01), Agent (AGT-CAIRO-01), and POS Terminal

INSERT INTO users (user_id, full_name, password_hash, is_manually_blocked, velocity_blocked_until, created_at)
VALUES (
    '11111111-1111-1111-1111-111111111101',
    'System Operations Admin',
    'sha256$0123456789abcdef0123456789abcdef$' || encode(
        sha256(convert_to('0123456789abcdef0123456789abcdef' || 'AdminPass#2026', 'UTF8')),
        'hex'
    ),
    FALSE,
    NULL,
    CURRENT_TIMESTAMP
)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO admins (user_id, employee_code, role_scope, is_active)
VALUES (
    '11111111-1111-1111-1111-111111111101',
    'EMP-ADMIN-01',
    'SUPER_ADMIN',
    TRUE
)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO users (user_id, full_name, password_hash, is_manually_blocked, velocity_blocked_until, created_at)
VALUES (
    '11111111-1111-1111-1111-111111111102',
    'Cairo Downtown PayLink Agent',
    'sha256$fedcba9876543210fedcba9876543210$' || encode(
        sha256(convert_to('fedcba9876543210fedcba9876543210' || 'AgentPass#2026', 'UTF8')),
        'hex'
    ),
    FALSE,
    NULL,
    CURRENT_TIMESTAMP
)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO agents (user_id, agent_code, business_name, is_active)
VALUES (
    '11111111-1111-1111-1111-111111111102',
    'AGT-CAIRO-01',
    'Tahrir Express Retail Hub',
    TRUE
)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO financial_accounts (account_id, account_type, currency, created_at)
VALUES (
    '33333333-3333-3333-3333-333333333301',
    'POS_TERMINAL',
    'EGP',
    CURRENT_TIMESTAMP
)
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO pos_terminals (account_id, terminal_id, agent_id, serial_number, daily_bill_limit, is_active)
VALUES (
    '33333333-3333-3333-3333-333333333301',
    '33333333-3333-3333-3333-333333333302',
    '11111111-1111-1111-1111-111111111102',
    'POS-CAIRO-001',
    50000.00,
    TRUE
)
ON CONFLICT (account_id) DO NOTHING;
