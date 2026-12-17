-- Existing settlements have already emitted events. Only new settlements opt in.
ALTER TABLE payment_execution ADD COLUMN notification_due_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX ix_payment_notification_due ON payment_execution(notification_due_at);
