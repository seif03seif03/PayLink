CREATE TABLE audit_operation_lock (
	operation_id VARCHAR(200) PRIMARY KEY
);

CREATE TABLE audit_record (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	actor_account_id UUID,
	payment_id UUID,
	ledger_entry_id UUID,
	operation_id VARCHAR(200) NOT NULL,
	action VARCHAR(100) NOT NULL,
	reason VARCHAR(1000) NOT NULL,
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
	before_state VARCHAR(4000),
	after_state VARCHAR(4000),
	CONSTRAINT uk_audit_record_operation UNIQUE (operation_id)
);

CREATE INDEX idx_audit_record_payment_time
	ON audit_record (payment_id, occurred_at);
CREATE INDEX idx_audit_record_actor_time
	ON audit_record (actor_account_id, occurred_at);

CREATE FUNCTION reject_audit_record_mutation() RETURNS trigger AS $$
BEGIN
	RAISE EXCEPTION 'audit records are append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_record_append_only
	BEFORE UPDATE OR DELETE ON audit_record
	FOR EACH ROW EXECUTE FUNCTION reject_audit_record_mutation();
