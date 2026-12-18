CREATE TABLE payment_execution (
    payment_id UUID PRIMARY KEY,
    payment_reference VARCHAR(100) NOT NULL UNIQUE,
    account_id UUID NOT NULL,
    agent_id UUID,
    service_id UUID NOT NULL,
    biller_code VARCHAR(100) NOT NULL,
    bill_amount NUMERIC(12,2) NOT NULL CHECK (bill_amount > 0),
    fee_amount NUMERIC(12,2) NOT NULL CHECK (fee_amount >= 0),
    status VARCHAR(20) NOT NULL CHECK (status IN
        ('INITIATED','FUNDS_HELD','SENT_TO_BILLER','UNKNOWN','COMPLETED','FAILED','REFUNDED')),
    due_at TIMESTAMP WITH TIME ZONE,
    unknown_at TIMESTAMP WITH TIME ZONE,
    query_count INTEGER NOT NULL DEFAULT 0 CHECK (query_count BETWEEN 0 AND 3),
    decision VARCHAR(20) CHECK (decision IN ('COMPLETED','FAILED')),
    decision_reason TEXT
);
CREATE INDEX ix_execution_due ON payment_execution(due_at);

CREATE TABLE payment_submission_input (
    payment_id UUID REFERENCES payment_execution(payment_id),
    input_name VARCHAR(255),
    input_value TEXT NOT NULL,
    PRIMARY KEY (payment_id, input_name)
);

CREATE TABLE payment_execution_history (
    sequence_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment_execution(payment_id),
    status VARCHAR(20) NOT NULL,
    reason TEXT,
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(payment_id, status)
);

CREATE TABLE payment_execution_evidence (
    event_id VARCHAR(255) PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment_execution(payment_id),
    source_type VARCHAR(30) NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    provider_reference TEXT,
    reason TEXT,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL
);
