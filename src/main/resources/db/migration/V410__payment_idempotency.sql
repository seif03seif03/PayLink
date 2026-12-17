CREATE TABLE payment_idempotency (
	idempotency_id UUID PRIMARY KEY,
	account_id UUID NOT NULL,
	idempotency_key VARCHAR(255) NOT NULL,
	request_fingerprint VARCHAR(64) NOT NULL,
	payment_id UUID NOT NULL UNIQUE,
	payment_reference VARCHAR(100) NOT NULL UNIQUE,
	payment_status VARCHAR(20) NOT NULL,
	rejection_reason VARCHAR(100),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT uk_payment_idempotency_account_key UNIQUE (account_id, idempotency_key),
	CONSTRAINT ck_payment_idempotency_status CHECK (payment_status IN ('FUNDS_HELD', 'REJECTED')),
	CONSTRAINT ck_payment_idempotency_rejection CHECK (
		(payment_status = 'REJECTED' AND rejection_reason IS NOT NULL)
		OR (payment_status = 'FUNDS_HELD' AND rejection_reason IS NULL)
	)
);

CREATE TABLE payment_idempotency_lock (
	account_id UUID PRIMARY KEY
);
