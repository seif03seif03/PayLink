CREATE TABLE quote_snapshot (
	quote_id UUID PRIMARY KEY,
	account_id UUID NOT NULL,
	agent_account_id UUID,
	service_id UUID NOT NULL,
	biller_code VARCHAR(100) NOT NULL,
	service_code VARCHAR(100) NOT NULL,
	customer_input_fingerprint VARCHAR(64) NOT NULL,
	bill_amount NUMERIC(12,2) NOT NULL,
	fee_amount NUMERIC(12,2) NOT NULL,
	total_amount NUMERIC(12,2) NOT NULL,
	fee_rule_reference VARCHAR(255) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
	consumed_by_payment_id UUID UNIQUE,
	consumed_at TIMESTAMP WITH TIME ZONE,
	CONSTRAINT ck_quote_snapshot_amounts CHECK (
		bill_amount >= 0 AND fee_amount >= 0 AND total_amount = bill_amount + fee_amount
	),
	CONSTRAINT ck_quote_snapshot_lifetime CHECK (created_at < expires_at),
	CONSTRAINT ck_quote_snapshot_consumption CHECK (
		(consumed_by_payment_id IS NULL AND consumed_at IS NULL)
		OR (consumed_by_payment_id IS NOT NULL AND consumed_at IS NOT NULL)
	)
);

CREATE INDEX idx_quote_snapshot_account_expiry
	ON quote_snapshot (account_id, expires_at) WHERE consumed_by_payment_id IS NULL;
