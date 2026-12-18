CREATE TABLE biller_input_fields (
                                     field_id      UUID         PRIMARY KEY,
                                     biller_id     UUID         NOT NULL REFERENCES billers (biller_id),
                                     field_key     VARCHAR(50)  NOT NULL,
                                     label         VARCHAR(100) NOT NULL,
                                     data_type     VARCHAR(20)  NOT NULL DEFAULT 'STRING',
                                     pattern       VARCHAR(200),
                                     min_length    INTEGER,
                                     max_length    INTEGER,
                                     required      BOOLEAN      NOT NULL DEFAULT TRUE,
                                     display_order INTEGER      NOT NULL DEFAULT 1,
                                     CONSTRAINT uq_biller_input_field UNIQUE (biller_id, field_key),
                                     CONSTRAINT chk_biller_input_data_type CHECK (data_type IN ('STRING', 'NUMBER'))
);

CREATE INDEX idx_biller_input_fields_biller_id ON biller_input_fields (biller_id);

-- Seed values are my assumptions. Adjust the patterns to match the mock contracts.
INSERT INTO biller_input_fields
(field_id, biller_id, field_key, label, data_type, pattern, min_length, max_length, required, display_order)
VALUES
    ('88888888-8888-8888-8888-888888888801', '44444444-4444-4444-4444-444444444401', 'meterNumber',   'Meter number',   'NUMBER', '^[0-9]{6,12}$',  6, 12, TRUE, 1),
    ('88888888-8888-8888-8888-888888888802', '44444444-4444-4444-4444-444444444402', 'accountNumber', 'Account number', 'NUMBER', '^[0-9]{6,12}$',  6, 12, TRUE, 1),
    ('88888888-8888-8888-8888-888888888803', '44444444-4444-4444-4444-444444444403', 'phoneNumber',   'Phone number',   'NUMBER', '^01[0-9]{9}$',  11, 11, TRUE, 1),
    ('88888888-8888-8888-8888-888888888804', '44444444-4444-4444-4444-444444444404', 'subscriberId',  'Subscriber ID',  'STRING', '^[A-Za-z0-9]{6,15}$', 6, 15, TRUE, 1);