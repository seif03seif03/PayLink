CREATE TABLE payment_event_delivery (
    event_id UUID NOT NULL,
    consumer VARCHAR(30) NOT NULL,
    payment_id UUID NOT NULL,
    account_id UUID NOT NULL,
    payment_reference VARCHAR(255) NOT NULL,
    status VARCHAR(30) NOT NULL,
    bill_amount NUMERIC(12,2) NOT NULL,
    fee_amount NUMERIC(12,2) NOT NULL,
    total_amount NUMERIC(12,2) NOT NULL,
    reason TEXT,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    biller_code VARCHAR(100) NOT NULL,
    delivered_at TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (event_id, consumer)
);
CREATE INDEX idx_payment_event_delivery_pending ON payment_event_delivery (consumer, occurred_at)
    WHERE delivered_at IS NULL;

CREATE TABLE reconciliation_payment_event (
    event_id UUID PRIMARY KEY,
    payment_id UUID NOT NULL,
    payment_reference VARCHAR(255) NOT NULL,
    biller_code VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL,
    bill_amount NUMERIC(12,2) NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_reconciliation_payment_event_biller ON reconciliation_payment_event (biller_code, occurred_at);
