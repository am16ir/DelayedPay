ALTER TABLE fee_configs
ALTER COLUMN percentage_rate TYPE DECIMAL(12, 5);

ALTER TABLE fee_configs
    ADD COLUMN fee_type VARCHAR(30) NOT NULL;