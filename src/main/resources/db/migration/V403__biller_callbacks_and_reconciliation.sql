CREATE TABLE callback_event (
	provider_event_id VARCHAR(255) PRIMARY KEY,
	payment_reference VARCHAR(255) NOT NULL,
	result_status VARCHAR(30) NOT NULL,
	biller_amount NUMERIC(12,2) NOT NULL,
	signature_valid BOOLEAN NOT NULL,
	received_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_callback_payment_reference
	ON callback_event (payment_reference, received_at);

CREATE TABLE reconciliation_batch (
	batch_id UUID PRIMARY KEY,
	biller_code VARCHAR(100) NOT NULL,
	business_date DATE NOT NULL,
	file_name VARCHAR(255) NOT NULL,
	file_hash VARCHAR(64) NOT NULL,
	status VARCHAR(30) NOT NULL,
	received_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT uk_reconciliation_batch_file
		UNIQUE (biller_code, business_date, file_hash)
);

CREATE TABLE reconciliation_line (
	line_id UUID PRIMARY KEY,
	batch_id UUID NOT NULL,
	line_number INTEGER NOT NULL,
	payment_reference VARCHAR(255),
	biller_reference VARCHAR(255),
	biller_amount NUMERIC(12,2),
	settlement_status VARCHAR(30),
	result VARCHAR(40) NOT NULL,
	difference_reason VARCHAR(500),
	CONSTRAINT fk_reconciliation_line_batch
		FOREIGN KEY (batch_id) REFERENCES reconciliation_batch (batch_id)
		ON DELETE CASCADE,
	CONSTRAINT uk_reconciliation_batch_line
		UNIQUE (batch_id, line_number)
);

CREATE INDEX idx_reconciliation_line_reference
	ON reconciliation_line (payment_reference);
