CREATE TABLE ledger_posting_lock (
	operation_id VARCHAR(255) PRIMARY KEY
);

CREATE TABLE ledger_posting_operation (
	operation_id VARCHAR(255) PRIMARY KEY,
	fingerprint CHAR(64) NOT NULL,
	actor_account_id UUID,
	payment_id UUID,
	reason VARCHAR(1000) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_ledger_posting_payment FOREIGN KEY (payment_id)
		REFERENCES payment_record(payment_id)
);

ALTER TABLE ledger_entry ADD CONSTRAINT fk_ledger_entry_operation
	FOREIGN KEY (operation_id) REFERENCES ledger_posting_operation(operation_id);

CREATE INDEX idx_ledger_posting_payment_time
	ON ledger_posting_operation (payment_id, created_at);

CREATE FUNCTION reject_ledger_posting_operation_mutation() RETURNS trigger AS $$
BEGIN
	RAISE EXCEPTION 'ledger posting operations are append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_posting_operation_append_only
	BEFORE UPDATE OR DELETE ON ledger_posting_operation
	FOR EACH ROW EXECUTE FUNCTION reject_ledger_posting_operation_mutation();
