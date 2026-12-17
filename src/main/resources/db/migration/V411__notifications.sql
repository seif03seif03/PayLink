CREATE TABLE notification_template (
	template_id UUID PRIMARY KEY,
	template_code VARCHAR(100) NOT NULL UNIQUE,
	channel VARCHAR(10) NOT NULL,
	payment_status VARCHAR(20) NOT NULL,
	body_template VARCHAR(2000) NOT NULL,
	active BOOLEAN NOT NULL,
	CONSTRAINT ck_notification_template_channel CHECK (channel IN ('SMS', 'PUSH')),
	CONSTRAINT ck_notification_template_status CHECK (payment_status IN ('COMPLETED', 'FAILED'))
);

CREATE TABLE notification (
	notification_id UUID PRIMARY KEY,
	event_id UUID NOT NULL,
	payment_id UUID NOT NULL,
	recipient_account_id UUID NOT NULL,
	channel VARCHAR(10) NOT NULL,
	template_code VARCHAR(100) NOT NULL,
	rendered_message VARCHAR(2000) NOT NULL,
	delivery_status VARCHAR(20) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT uk_notification_event_channel UNIQUE (event_id, channel),
	CONSTRAINT ck_notification_channel CHECK (channel IN ('SMS', 'PUSH')),
	CONSTRAINT ck_notification_delivery_status CHECK (
		delivery_status IN ('PENDING', 'PENDING_RETRY', 'DELIVERED', 'UNDELIVERED')
	)
);

CREATE TABLE notification_delivery_attempt (
	attempt_id UUID PRIMARY KEY,
	notification_id UUID NOT NULL REFERENCES notification(notification_id),
	attempted_at TIMESTAMP WITH TIME ZONE NOT NULL,
	delivered BOOLEAN NOT NULL,
	failure_reason VARCHAR(500),
	CONSTRAINT ck_notification_attempt_outcome CHECK (
		(delivered = TRUE AND failure_reason IS NULL)
		OR (delivered = FALSE AND failure_reason IS NOT NULL)
	)
);

CREATE INDEX ix_notification_attempt_notification_time
	ON notification_delivery_attempt (notification_id, attempted_at);

INSERT INTO notification_template (template_id, template_code, channel, payment_status,
	body_template, active) VALUES
	('01010101-0101-0101-0101-010101010101', 'PAYMENT_COMPLETED_SMS', 'SMS', 'COMPLETED',
	 'Payment {{reference}} completed. Total EGP {{total}}.', TRUE),
	('02020202-0202-0202-0202-020202020202', 'PAYMENT_COMPLETED_PUSH', 'PUSH', 'COMPLETED',
	 'Payment {{reference}} completed. Total EGP {{total}}.', TRUE),
	('03030303-0303-0303-0303-030303030303', 'PAYMENT_FAILED_SMS', 'SMS', 'FAILED',
	 'Payment {{reference}} failed: {{reason}}.', TRUE),
	('04040404-0404-0404-0404-040404040404', 'PAYMENT_FAILED_PUSH', 'PUSH', 'FAILED',
	 'Payment {{reference}} failed: {{reason}}.', TRUE);
