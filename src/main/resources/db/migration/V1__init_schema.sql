-- ============================================================================
-- Flyway Migration: V1__init_schema.sql
-- Target Database : PostgreSQL 17
-- Application     : PayLink Digital Wallet & Utility Bill-Payment Backend
-- ============================================================================

-- ============================================================================
-- SECTION 1: USER SUPERTYPE, SUBTYPES & ACCESS CONTROL
-- ============================================================================

CREATE TABLE users (
    user_id                UUID         PRIMARY KEY,
    full_name              VARCHAR(255) NOT NULL,
    password_hash          VARCHAR(255) NOT NULL,
    is_manually_blocked    BOOLEAN      NOT NULL DEFAULT FALSE,
    velocity_blocked_until TIMESTAMPTZ,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE customers (
    user_id          UUID           PRIMARY KEY REFERENCES users (user_id),
    mobile_number    VARCHAR(11)    NOT NULL UNIQUE,
    national_id      VARCHAR(14)    NOT NULL UNIQUE,
    date_of_birth    DATE           NOT NULL,
    tier             VARCHAR(20)    NOT NULL DEFAULT 'BASIC',
    daily_bill_limit DECIMAL(12, 2) NOT NULL DEFAULT 5000.00,
    verified_at      TIMESTAMPTZ,
    CONSTRAINT chk_customers_mobile_format CHECK (mobile_number ~ '^[0-9]{11}$'),
    CONSTRAINT chk_customers_national_id_format CHECK (national_id ~ '^[0-9]{14}$'),
    CONSTRAINT chk_customers_tier CHECK (tier IN ('BASIC', 'VERIFIED')),
    CONSTRAINT chk_customers_daily_bill_limit CHECK (daily_bill_limit >= 0)
);

CREATE TABLE agents (
    user_id       UUID         PRIMARY KEY REFERENCES users (user_id),
    agent_code    VARCHAR(50)  NOT NULL UNIQUE,
    business_name VARCHAR(255) NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE admins (
    user_id       UUID         PRIMARY KEY REFERENCES users (user_id),
    employee_code VARCHAR(50)  NOT NULL UNIQUE,
    role_scope    VARCHAR(100) NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE account_blocks (
    block_id   UUID         PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (user_id),
    type       VARCHAR(20)  NOT NULL,
    reason     VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ,
    created_by VARCHAR(100) NOT NULL,
    CONSTRAINT chk_account_blocks_type CHECK (type IN ('MANUAL', 'VELOCITY'))
);

CREATE TABLE kyc_requests (
    kyc_request_id        UUID         PRIMARY KEY,
    customer_id           UUID         NOT NULL REFERENCES customers (user_id),
    reviewed_by_admin_id  UUID         REFERENCES admins (user_id),
    national_id_front_ref VARCHAR(512) NOT NULL,
    national_id_back_ref  VARCHAR(512) NOT NULL,
    live_selfie_ref       VARCHAR(512) NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING_REVIEW',
    rejection_reason      VARCHAR(500),
    submitted_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at           TIMESTAMPTZ,
    CONSTRAINT chk_kyc_requests_status CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_kyc_requests_no_self_review CHECK (
        reviewed_by_admin_id IS NULL OR reviewed_by_admin_id <> customer_id
    ),
    CONSTRAINT chk_kyc_requests_rejection_reason CHECK (
        status <> 'REJECTED' OR rejection_reason IS NOT NULL
    )
);

-- ============================================================================
-- SECTION 2: FINANCIAL ACCOUNTS (ZERO STORED BALANCES - FR-5)
-- ============================================================================

CREATE TABLE financial_accounts (
    account_id   UUID        PRIMARY KEY,
    account_type VARCHAR(20) NOT NULL,
    currency     VARCHAR(3)  NOT NULL DEFAULT 'EGP',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_financial_accounts_type CHECK (account_type IN ('WALLET', 'POS_TERMINAL')),
    CONSTRAINT chk_financial_accounts_currency CHECK (currency = 'EGP')
);

CREATE TABLE wallets (
    account_id  UUID PRIMARY KEY REFERENCES financial_accounts (account_id),
    wallet_id   UUID NOT NULL UNIQUE,
    customer_id UUID NOT NULL UNIQUE REFERENCES customers (user_id)
);

CREATE TABLE pos_terminals (
    account_id       UUID           PRIMARY KEY REFERENCES financial_accounts (account_id),
    terminal_id      UUID           NOT NULL UNIQUE,
    agent_id         UUID           NOT NULL REFERENCES agents (user_id),
    serial_number    VARCHAR(100)   NOT NULL UNIQUE,
    daily_bill_limit DECIMAL(12, 2) NOT NULL,
    is_active        BOOLEAN        NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_pos_terminals_daily_bill_limit CHECK (daily_bill_limit >= 0)
);

-- ============================================================================
-- SECTION 3: BILLER CATALOG & RUNTIME CONFIGURATION
-- ============================================================================

CREATE TABLE billers (
    biller_id   UUID         PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL UNIQUE,
    name        VARCHAR(255) NOT NULL,
    category    VARCHAR(50)  NOT NULL,
    api_version VARCHAR(20)  NOT NULL,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE fee_configs (
    fee_config_id      UUID           PRIMARY KEY,
    fixed_fee          DECIMAL(12, 2) NOT NULL,
    percentage_rate    DECIMAL(12, 2) NOT NULL,
    min_percentage_fee DECIMAL(12, 2) NOT NULL,
    tier_threshold     DECIMAL(12, 2) NOT NULL,
    low_tier_fee       DECIMAL(12, 2) NOT NULL,
    high_tier_fee      DECIMAL(12, 2) NOT NULL,
    promo_biller_code  VARCHAR(50),
    promo_start        DATE,
    promo_end          DATE,
    commission_rate    DECIMAL(12, 2) NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_fee_configs_non_negative CHECK (
        fixed_fee >= 0
        AND percentage_rate >= 0
        AND min_percentage_fee >= 0
        AND tier_threshold >= 0
        AND low_tier_fee >= 0
        AND high_tier_fee >= 0
        AND commission_rate >= 0
    ),
    CONSTRAINT chk_fee_configs_promo_dates CHECK (
        promo_end IS NULL OR promo_start IS NULL OR promo_end >= promo_start
    )
);

CREATE TABLE limit_configs (
    limit_config_id      UUID           PRIMARY KEY,
    min_single_payment   DECIMAL(12, 2) NOT NULL,
    max_single_payment   DECIMAL(12, 2) NOT NULL,
    basic_daily_limit    DECIMAL(12, 2) NOT NULL,
    verified_daily_limit DECIMAL(12, 2) NOT NULL,
    terminal_daily_limit DECIMAL(12, 2) NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_limit_configs_non_negative CHECK (
        min_single_payment >= 0
        AND max_single_payment >= 0
        AND basic_daily_limit >= 0
        AND verified_daily_limit >= 0
        AND terminal_daily_limit >= 0
    ),
    CONSTRAINT chk_limit_configs_ranges CHECK (
        max_single_payment >= min_single_payment
        AND verified_daily_limit >= basic_daily_limit
    )
);

CREATE TABLE velocity_configs (
    velocity_config_id UUID        PRIMARY KEY,
    max_attempts       INTEGER     NOT NULL,
    window_seconds     INTEGER     NOT NULL,
    block_minutes      INTEGER     NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_velocity_configs_positive CHECK (
        max_attempts > 0 AND window_seconds > 0 AND block_minutes > 0
    )
);

-- ============================================================================
-- SECTION 4: TRANSACTIONS, TOP-UPS, BILL PAYMENTS, REFUNDS & STATE HISTORY
-- ============================================================================

CREATE TABLE transactions (
    transaction_id   UUID           PRIMARY KEY,
    account_id       UUID           NOT NULL REFERENCES financial_accounts (account_id),
    transaction_type VARCHAR(20)    NOT NULL,
    idempotency_key  VARCHAR(128)   NOT NULL,
    principal_amount DECIMAL(12, 2) NOT NULL,
    fee_amount       DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    total_amount     DECIMAL(12, 2) NOT NULL,
    status           VARCHAR(20)    NOT NULL DEFAULT 'INITIATED',
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_transactions_account_idempotency UNIQUE (account_id, idempotency_key),
    CONSTRAINT chk_transactions_type CHECK (transaction_type IN ('TOP_UP', 'BILL_PAYMENT', 'REFUND')),
    CONSTRAINT chk_transactions_status CHECK (
        status IN ('INITIATED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'REJECTED', 'REFUNDED')
    ),
    CONSTRAINT chk_transactions_amounts CHECK (
        principal_amount >= 0 AND fee_amount >= 0 AND total_amount >= 0
    )
);

CREATE TABLE top_ups (
    transaction_id          UUID         PRIMARY KEY REFERENCES transactions (transaction_id),
    pos_terminal_account_id UUID         REFERENCES pos_terminals (account_id),
    channel                 VARCHAR(20)  NOT NULL,
    card_last4              VARCHAR(4),
    external_auth_ref       VARCHAR(128),
    CONSTRAINT chk_top_ups_channel CHECK (channel IN ('SIMULATED_CARD', 'AGENT_CASH')),
    CONSTRAINT chk_top_ups_card_last4 CHECK (card_last4 IS NULL OR card_last4 ~ '^[0-9]{4}$')
);

CREATE TABLE bill_payments (
    transaction_id     UUID         PRIMARY KEY REFERENCES transactions (transaction_id),
    biller_id          UUID         NOT NULL REFERENCES billers (biller_id),
    payment_reference  VARCHAR(100) NOT NULL UNIQUE,
    bill_ref           VARCHAR(100) NOT NULL,
    subscriber_account VARCHAR(100) NOT NULL,
    customer_phone     VARCHAR(11),
    biller_reference   VARCHAR(128),
    biller_callback_id VARCHAR(128),
    state              VARCHAR(20)  NOT NULL DEFAULT 'INITIATED',
    failure_reason     VARCHAR(500),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_bill_payments_biller_callback_id UNIQUE (biller_callback_id),
    CONSTRAINT chk_bill_payments_state CHECK (
        state IN (
            'INITIATED',
            'FUNDS_HELD',
            'SENT_TO_BILLER',
            'COMPLETED',
            'FAILED',
            'UNKNOWN',
            'REJECTED',
            'REFUNDED'
        )
    )
);

CREATE TABLE refunds (
    transaction_id              UUID         PRIMARY KEY REFERENCES transactions (transaction_id),
    bill_payment_transaction_id UUID         NOT NULL UNIQUE REFERENCES bill_payments (transaction_id),
    refund_reason               VARCHAR(500) NOT NULL,
    refunded_at                 TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE payment_state_transitions (
    transition_id               UUID         PRIMARY KEY,
    bill_payment_transaction_id UUID         NOT NULL REFERENCES bill_payments (transaction_id),
    from_state                  VARCHAR(20),
    to_state                    VARCHAR(20)  NOT NULL,
    occurred_at                 TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    trigger                     VARCHAR(100) NOT NULL,
    reason                      VARCHAR(500),
    CONSTRAINT chk_payment_state_transitions_from CHECK (
        from_state IS NULL OR from_state IN (
            'INITIATED',
            'FUNDS_HELD',
            'SENT_TO_BILLER',
            'COMPLETED',
            'FAILED',
            'UNKNOWN',
            'REJECTED',
            'REFUNDED'
        )
    ),
    CONSTRAINT chk_payment_state_transitions_to CHECK (
        to_state IN (
            'INITIATED',
            'FUNDS_HELD',
            'SENT_TO_BILLER',
            'COMPLETED',
            'FAILED',
            'UNKNOWN',
            'REJECTED',
            'REFUNDED'
        )
    )
);

CREATE TABLE notifications (
    notification_id             UUID        PRIMARY KEY,
    bill_payment_transaction_id UUID        NOT NULL REFERENCES bill_payments (transaction_id),
    channel                     VARCHAR(20) NOT NULL,
    status                      VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts                    INTEGER     NOT NULL DEFAULT 0,
    last_attempt_at             TIMESTAMPTZ,
    CONSTRAINT chk_notifications_channel CHECK (channel IN ('SMS', 'PUSH')),
    CONSTRAINT chk_notifications_status CHECK (status IN ('PENDING', 'DELIVERED', 'UNDELIVERED')),
    CONSTRAINT chk_notifications_attempts CHECK (attempts >= 0)
);

-- ============================================================================
-- SECTION 5: PAYMENT HOLDS, APPEND-ONLY LEDGER & APPEND-ONLY AUDIT LOGS
-- ============================================================================

CREATE TABLE payment_holds (
    hold_id                     UUID           PRIMARY KEY,
    account_id                  UUID           NOT NULL REFERENCES financial_accounts (account_id),
    bill_payment_transaction_id UUID           NOT NULL UNIQUE REFERENCES bill_payments (transaction_id),
    amount                      DECIMAL(12, 2) NOT NULL,
    status                      VARCHAR(20)    NOT NULL DEFAULT 'ACTIVE',
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at                 TIMESTAMPTZ,
    CONSTRAINT chk_payment_holds_amount CHECK (amount >= 0),
    CONSTRAINT chk_payment_holds_status CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED'))
);

CREATE TABLE ledger_entries (
    entry_id             UUID           PRIMARY KEY,
    account_id           UUID           NOT NULL REFERENCES financial_accounts (account_id),
    transaction_id       UUID           NOT NULL REFERENCES transactions (transaction_id),
    reversal_of_entry_id UUID           UNIQUE REFERENCES ledger_entries (entry_id),
    type                 VARCHAR(20)    NOT NULL,
    direction            VARCHAR(10)    NOT NULL,
    amount               DECIMAL(12, 2) NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ledger_entries_type CHECK (
        type IN ('TOP_UP', 'BILL_PAYMENT', 'SERVICE_FEE', 'AGENT_COMMISSION', 'REFUND', 'REVERSAL')
    ),
    CONSTRAINT chk_ledger_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_ledger_entries_amount CHECK (amount >= 0)
);

CREATE TABLE audit_logs (
    audit_id           UUID         PRIMARY KEY,
    actor_id           VARCHAR(100) NOT NULL,
    actor_component    VARCHAR(100) NOT NULL,
    target_entity_type VARCHAR(50)  NOT NULL,
    target_entity_id   VARCHAR(100) NOT NULL,
    ledger_entry_id    UUID         UNIQUE REFERENCES ledger_entries (entry_id),
    payment_hold_id    UUID         UNIQUE REFERENCES payment_holds (hold_id),
    occurred_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reason_code        VARCHAR(100),
    details            TEXT
);

-- ============================================================================
-- SECTION 6: APPEND-ONLY IMMUTABILITY TRIGGERS (FR-5 & FR-25)
-- ============================================================================

CREATE OR REPLACE FUNCTION prevent_append_only_modification()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Table % is append-only: % operations are strictly prohibited.', TG_TABLE_NAME, TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_entries_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW
    EXECUTE FUNCTION prevent_append_only_modification();

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION prevent_append_only_modification();

-- ============================================================================
-- SECTION 7: FOREIGN KEY & PAYMENT REFERENCE INDEXES
-- ============================================================================

CREATE INDEX idx_account_blocks_user_id ON account_blocks (user_id);
CREATE INDEX idx_kyc_requests_customer_id ON kyc_requests (customer_id);
CREATE INDEX idx_kyc_requests_reviewed_by_admin_id ON kyc_requests (reviewed_by_admin_id);
CREATE INDEX idx_pos_terminals_agent_id ON pos_terminals (agent_id);

CREATE INDEX idx_transactions_account_created ON transactions (account_id, created_at DESC);
CREATE INDEX idx_top_ups_pos_terminal_account_id ON top_ups (pos_terminal_account_id);

CREATE INDEX idx_bill_payments_biller_id ON bill_payments (biller_id);
CREATE INDEX idx_bill_payments_payment_reference ON bill_payments (payment_reference);
CREATE INDEX idx_bill_payments_bill_ref ON bill_payments (bill_ref);
CREATE INDEX idx_bill_payments_biller_reference ON bill_payments (biller_reference);

CREATE INDEX idx_payment_state_transitions_bill_payment_tx_id ON payment_state_transitions (bill_payment_transaction_id);
CREATE INDEX idx_notifications_bill_payment_tx_id ON notifications (bill_payment_transaction_id);

CREATE INDEX idx_payment_holds_account_status ON payment_holds (account_id, status);
CREATE INDEX idx_ledger_entries_account_created ON ledger_entries (account_id, created_at DESC);
CREATE INDEX idx_ledger_entries_transaction_id ON ledger_entries (transaction_id);
CREATE INDEX idx_audit_logs_target_entity ON audit_logs (target_entity_type, target_entity_id);