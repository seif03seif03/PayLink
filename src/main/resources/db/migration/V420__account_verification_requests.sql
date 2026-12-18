CREATE TABLE account_verification_request (
	request_id UUID PRIMARY KEY,
	account_id UUID NOT NULL REFERENCES user_account(user_id),
	simulated_id VARCHAR(100) NOT NULL,
	status VARCHAR(20) NOT NULL,
	submitted_at TIMESTAMP WITH TIME ZONE NOT NULL,
	decided_by UUID REFERENCES user_account(user_id),
	decision_reason VARCHAR(1000),
	decided_at TIMESTAMP WITH TIME ZONE,
	CONSTRAINT ck_account_verification_request_status
		CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
	CONSTRAINT ck_account_verification_request_decision
		CHECK ((status = 'PENDING' AND decided_by IS NULL AND decision_reason IS NULL
				AND decided_at IS NULL)
			OR (status IN ('APPROVED', 'REJECTED') AND decided_by IS NOT NULL
				AND decision_reason IS NOT NULL AND decided_at IS NOT NULL))
);

CREATE INDEX idx_account_verification_request_status_submitted
	ON account_verification_request (status, submitted_at);
CREATE INDEX idx_account_verification_request_account
	ON account_verification_request (account_id, submitted_at);
