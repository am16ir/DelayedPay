-- Time-bound bill inquiry quotes persisted for US-08.
-- A quote captures the fee breakdown preview for a customer/subscriber reference and expires
-- without holding or deducting any wallet funds.

CREATE TABLE bill_inquiry_quotes (
    inquiry_id        UUID          PRIMARY KEY,
    user_id           UUID          NOT NULL REFERENCES users (user_id),
    biller_code       VARCHAR(50)   NOT NULL REFERENCES billers (code),
    biller_name       VARCHAR(255)  NOT NULL,
    bill_ref          VARCHAR(100)  NOT NULL,
    biller_reference  VARCHAR(128),
    principal_amount  DECIMAL(12, 2) NOT NULL,
    service_fee       DECIMAL(12, 2) NOT NULL,
    total_amount      DECIMAL(12, 2) NOT NULL,
    promo_applied     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at        TIMESTAMPTZ   NOT NULL,
    CONSTRAINT chk_bill_inquiry_quotes_amounts CHECK (
        principal_amount >= 0
        AND service_fee >= 0
        AND total_amount >= 0
    ),
    CONSTRAINT chk_bill_inquiry_quotes_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_bill_inquiry_quotes_user_created
    ON bill_inquiry_quotes (user_id, created_at DESC);
