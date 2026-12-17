CREATE TABLE payment_wallet (
	owner_id VARCHAR(255) PRIMARY KEY,
	verification_level VARCHAR(20) NOT NULL DEFAULT 'BASIC',
	blocked_until TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE payment_quote (
	quote_id UUID PRIMARY KEY,
	owner_id VARCHAR(255) NOT NULL,
	agent_account_id UUID,
	service_id UUID NOT NULL,
	biller_code VARCHAR(100) NOT NULL,
	biller_reference VARCHAR(255) NOT NULL,
	customer_inputs TEXT NOT NULL,
	bill_amount NUMERIC(12,2) NOT NULL,
	fee_amount NUMERIC(12,2) NOT NULL,
	total_amount NUMERIC(12,2) NOT NULL,
	expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
	consumed_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE payment_record (
	payment_id UUID DEFAULT gen_random_uuid() NOT NULL UNIQUE,
	payment_reference VARCHAR(255) PRIMARY KEY,
	agent_account_id UUID,
	owner_id VARCHAR(255) NOT NULL,
	service_id UUID NOT NULL,
	biller_code VARCHAR(100) NOT NULL,
	biller_reference VARCHAR(255) NOT NULL,
	bill_amount NUMERIC(12,2) NOT NULL,
	fee_amount NUMERIC(12,2) NOT NULL,
	total_amount NUMERIC(12,2) NOT NULL,
	status VARCHAR(30) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT ck_payment_record_status CHECK (status IN
		('INITIATED', 'FUNDS_HELD', 'SENT_TO_BILLER', 'COMPLETED', 'FAILED', 'UNKNOWN', 'REJECTED', 'REFUNDED'))
);

CREATE INDEX idx_payment_owner_created ON payment_record(owner_id, created_at);
CREATE INDEX idx_payment_unknown_biller ON payment_record(biller_code, status, created_at);

CREATE TABLE payment_ledger_entry (
	entry_id UUID PRIMARY KEY,
	owner_id VARCHAR(255) NOT NULL,
	payment_reference VARCHAR(255),
	bucket VARCHAR(20) NOT NULL,
	amount NUMERIC(12,2) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	operation_id VARCHAR(255),
	CONSTRAINT ck_payment_ledger_bucket CHECK (bucket IN ('AVAILABLE', 'HELD')),
	CONSTRAINT fk_payment_ledger_payment FOREIGN KEY (payment_reference)
		REFERENCES payment_record(payment_reference)
);

CREATE INDEX idx_payment_ledger_owner_bucket ON payment_ledger_entry(owner_id, bucket);

CREATE TABLE payment_wallet_operation (
	operation_id VARCHAR(255) PRIMARY KEY,
	payment_id UUID,
	operation_type VARCHAR(40) NOT NULL,
	request_fingerprint VARCHAR(64) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_wallet_operation_payment FOREIGN KEY (payment_id)
		REFERENCES payment_record(payment_id),
	CONSTRAINT ck_wallet_operation_type CHECK (operation_type IN
		('HOLD', 'CAPTURE', 'RELEASE', 'AGENT_CASH_TRANSFER'))
);

CREATE TABLE payment_financial_entry (
	entry_id UUID PRIMARY KEY,
	payment_id UUID NOT NULL,
	operation_id VARCHAR(255) NOT NULL,
	entry_type VARCHAR(40) NOT NULL,
	account_id UUID,
	amount NUMERIC(12,2) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_payment_financial_entry_payment FOREIGN KEY (payment_id)
		REFERENCES payment_record(payment_id),
	CONSTRAINT uk_payment_financial_operation_type UNIQUE (operation_id, entry_type),
	CONSTRAINT ck_payment_financial_entry_type CHECK (entry_type IN
		('BILLER_SETTLEMENT', 'PAYLINK_FEE_INCOME', 'AGENT_COMMISSION'))
);

CREATE TABLE payment_record_idempotency (
	owner_id VARCHAR(255) NOT NULL,
	idempotency_key VARCHAR(255) NOT NULL,
	request_fingerprint VARCHAR(64) NOT NULL,
	payment_reference VARCHAR(255) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	PRIMARY KEY (owner_id, idempotency_key),
	CONSTRAINT fk_payment_record_idempotency_payment FOREIGN KEY (payment_reference)
		REFERENCES payment_record(payment_reference)
);

CREATE TABLE payment_record_attempt (
	owner_id VARCHAR(255) NOT NULL,
	idempotency_key VARCHAR(255) NOT NULL,
	attempted_at TIMESTAMP WITH TIME ZONE NOT NULL,
	PRIMARY KEY (owner_id, idempotency_key)
);

CREATE INDEX idx_payment_record_attempt_window ON payment_record_attempt(owner_id, attempted_at);

CREATE TABLE payment_resolution_event (
	resolution_id VARCHAR(255) PRIMARY KEY,
	payment_reference VARCHAR(255) NOT NULL,
	outcome VARCHAR(20) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_payment_resolution_payment FOREIGN KEY (payment_reference)
		REFERENCES payment_record(payment_reference)
);

CREATE TABLE payment_status_history (
	history_id UUID PRIMARY KEY,
	payment_reference VARCHAR(255) NOT NULL,
	from_status VARCHAR(30),
	to_status VARCHAR(30) NOT NULL,
	reason VARCHAR(500),
	changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_payment_history_payment FOREIGN KEY (payment_reference)
		REFERENCES payment_record(payment_reference)
);
