CREATE TABLE payment_attempt (
	payment_attempt_id VARCHAR(100) PRIMARY KEY,
	payment_id UUID NOT NULL UNIQUE,
	account_id UUID NOT NULL,
	total_amount NUMERIC(12,2) NOT NULL,
	attempted_at TIMESTAMP WITH TIME ZONE NOT NULL,
	account_status VARCHAR(20) NOT NULL,
	rejection_reason VARCHAR(100),
	CONSTRAINT ck_payment_attempt_amount CHECK (total_amount >= 0),
	CONSTRAINT ck_payment_attempt_account_status
		CHECK (account_status IN ('ACTIVE', 'BLOCKED', 'CLOSED')),
	CONSTRAINT ck_payment_attempt_rejection CHECK (
		(account_status = 'ACTIVE' AND rejection_reason IS NULL)
		OR (account_status IN ('BLOCKED', 'CLOSED') AND rejection_reason IS NOT NULL)
	)
);

CREATE INDEX idx_payment_attempt_account_time
	ON payment_attempt (account_id, attempted_at DESC);
