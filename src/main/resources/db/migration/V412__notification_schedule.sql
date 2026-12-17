ALTER TABLE notification ADD COLUMN next_attempt_at TIMESTAMP WITH TIME ZONE;

UPDATE notification SET next_attempt_at = created_at WHERE delivery_status = 'PENDING';

UPDATE notification n SET delivery_status = 'UNDELIVERED'
WHERE delivery_status = 'PENDING_RETRY' AND
    (SELECT COUNT(*) FROM notification_delivery_attempt a WHERE a.notification_id = n.notification_id) >= 4;

UPDATE notification n SET next_attempt_at = COALESCE(
    (SELECT MAX(a.attempted_at) FROM notification_delivery_attempt a WHERE a.notification_id = n.notification_id),
    n.created_at) + INTERVAL '1' MINUTE
WHERE delivery_status = 'PENDING_RETRY';

CREATE INDEX ix_notification_due ON notification (next_attempt_at, notification_id);
