ALTER TABLE fee_configs
ALTER COLUMN percentage_rate TYPE DECIMAL(12, 5);

ALTER TABLE billers
    ADD COLUMN fee_type VARCHAR(20) NOT NULL DEFAULT 'FIXED';

ALTER TABLE billers
    ADD CONSTRAINT chk_billers_fee_type
        CHECK (fee_type IN ('FIXED', 'PERCENTAGE', 'TIERED'));