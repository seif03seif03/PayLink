CREATE TABLE biller_job (
	job_id UUID PRIMARY KEY,
	job_type VARCHAR(20) NOT NULL,
	biller_code VARCHAR(100) NOT NULL,
	payment_reference VARCHAR(255) NOT NULL,
	attempt_number INTEGER NOT NULL,
	run_at TIMESTAMP WITH TIME ZONE NOT NULL,
	status VARCHAR(20) NOT NULL,
	payload TEXT NOT NULL,
	claimed_at TIMESTAMP WITH TIME ZONE,
	last_error VARCHAR(255),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT uk_biller_job_attempt
		UNIQUE (payment_reference, job_type, attempt_number),
	CONSTRAINT ck_biller_job_attempt_nonnegative
		CHECK (attempt_number >= 0),
	CONSTRAINT ck_biller_job_type
		CHECK (job_type IN ('SUBMIT', 'REQUERY')),
	CONSTRAINT ck_biller_job_status
		CHECK (status IN ('SCHEDULED', 'CLAIMED', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_biller_job_due
	ON biller_job (status, run_at);

ALTER TABLE biller_service
	ADD CONSTRAINT ck_biller_service_nonnegative_amounts
	CHECK (min_amount >= 0 AND max_amount >= 0);

ALTER TABLE service_input_field
	ADD CONSTRAINT ck_service_input_field_display_order
	CHECK (display_order >= 0);
