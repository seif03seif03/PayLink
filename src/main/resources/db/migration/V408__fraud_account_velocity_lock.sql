CREATE TABLE fraud_account_velocity_lock (
	account_id UUID PRIMARY KEY
);

ALTER TABLE payment_attempt
	DROP CONSTRAINT ck_payment_attempt_rejection;

ALTER TABLE payment_attempt
	ADD CONSTRAINT ck_payment_attempt_rejection CHECK (
		(account_status = 'ACTIVE')
		OR (account_status IN ('BLOCKED', 'CLOSED') AND rejection_reason IS NOT NULL)
	);
