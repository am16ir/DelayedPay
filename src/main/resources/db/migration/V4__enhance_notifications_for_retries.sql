
-- Add information needed to identify the notification event.
ALTER TABLE notifications
    ADD COLUMN event_type VARCHAR(30),
    ADD COLUMN next_attempt_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN last_error VARCHAR(1000),
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_event_type
        CHECK (
            event_type IS NULL
                OR event_type IN ('PAYMENT_COMPLETED', 'PAYMENT_FAILED')
            );

-- Existing pending notifications should be eligible for recovery.
UPDATE notifications
SET next_attempt_at = CURRENT_TIMESTAMP
WHERE status = 'PENDING';

-- Store the actual result of every delivery attempt.
CREATE TABLE notification_attempts (
                                       attempt_id UUID PRIMARY KEY,
                                       notification_id UUID NOT NULL
                                           REFERENCES notifications (notification_id) ON DELETE CASCADE,
                                       attempt_number INTEGER NOT NULL,
                                       attempted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                       result VARCHAR(20) NOT NULL,
                                       error_message VARCHAR(1000),

                                       CONSTRAINT chk_notification_attempt_number
                                           CHECK (attempt_number BETWEEN 1 AND 4),

                                       CONSTRAINT chk_notification_attempt_result
                                           CHECK (result IN ('SUCCESS', 'FAILED')),

                                       CONSTRAINT uq_notification_attempt_number
                                           UNIQUE (notification_id, attempt_number)
);

-- Efficiently find notifications that are due for retry.
CREATE INDEX idx_notifications_pending_retry
    ON notifications (next_attempt_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_notification_attempts_notification
    ON notification_attempts (notification_id, attempt_number);
