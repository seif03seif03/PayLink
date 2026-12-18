CREATE TABLE ledger_entry (
	ledger_entry_id UUID PRIMARY KEY,
	wallet_id UUID NOT NULL,
	payment_id UUID,
	hold_id UUID,
	bucket VARCHAR(20) NOT NULL,
	entry_type VARCHAR(40) NOT NULL,
	signed_amount NUMERIC(12, 2) NOT NULL,
	currency CHAR(3) NOT NULL DEFAULT 'EGP',
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	operation_id VARCHAR(255) NOT NULL,
	CONSTRAINT fk_ledger_entry_payment FOREIGN KEY (payment_id)
		REFERENCES payment_record(payment_id),
	CONSTRAINT ck_ledger_entry_bucket CHECK (bucket IN ('AVAILABLE', 'HELD')),
	CONSTRAINT ck_ledger_entry_type CHECK (entry_type IN
		('TOP_UP', 'HOLD', 'CAPTURE', 'RELEASE', 'REFUND', 'PAYLINK_FEE_INCOME',
		'AGENT_COMMISSION', 'AGENT_CASH_TRANSFER', 'REVERSAL', 'BILLER_SETTLEMENT')),
	CONSTRAINT ck_ledger_entry_nonzero CHECK (signed_amount <> 0),
	CONSTRAINT ck_ledger_entry_currency CHECK (currency = 'EGP'),
	CONSTRAINT ck_ledger_entry_operation_id CHECK (length(trim(operation_id)) > 0),
	CONSTRAINT uk_ledger_entry_operation UNIQUE
		(operation_id, wallet_id, bucket, entry_type)
);

CREATE INDEX idx_ledger_entry_wallet_bucket_time
	ON ledger_entry (wallet_id, bucket, created_at, ledger_entry_id);
CREATE INDEX idx_ledger_entry_wallet_time
	ON ledger_entry (wallet_id, created_at, ledger_entry_id);
CREATE INDEX idx_ledger_entry_payment_time
	ON ledger_entry (payment_id, created_at);

CREATE FUNCTION reject_ledger_entry_mutation() RETURNS trigger AS $$
BEGIN
	RAISE EXCEPTION 'ledger entries are append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_entry_append_only
	BEFORE UPDATE OR DELETE ON ledger_entry
	FOR EACH ROW EXECUTE FUNCTION reject_ledger_entry_mutation();
