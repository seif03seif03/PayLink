CREATE TABLE daily_payment_limit_lock (
	account_id UUID PRIMARY KEY
);

CREATE TABLE daily_payment_limit_reservation (
	operation_id VARCHAR(100) PRIMARY KEY,
	account_id UUID NOT NULL,
	bill_amount NUMERIC(12,2) NOT NULL,
	business_day_start TIMESTAMP WITH TIME ZONE NOT NULL,
	business_day_end TIMESTAMP WITH TIME ZONE NOT NULL,
	status VARCHAR(20) NOT NULL,
	CONSTRAINT ck_daily_payment_limit_amount CHECK (bill_amount > 0),
	CONSTRAINT ck_daily_payment_limit_day CHECK (business_day_start < business_day_end),
	CONSTRAINT ck_daily_payment_limit_status
		CHECK (status IN ('RESERVED', 'COMMITTED', 'RELEASED'))
);

CREATE INDEX idx_daily_payment_limit_account_day
	ON daily_payment_limit_reservation (account_id, business_day_start, status);
