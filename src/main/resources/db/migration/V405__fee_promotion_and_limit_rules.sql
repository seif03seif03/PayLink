CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE biller_service
	ADD CONSTRAINT uk_biller_service_id_biller UNIQUE (id, biller_id);

CREATE TABLE fee_rule (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	service_id UUID NOT NULL,
	biller_id UUID NOT NULL,
	rule_type VARCHAR(20) NOT NULL,
	fixed_amount NUMERIC(12,2),
	percentage_rate NUMERIC(7,4),
	minimum_fee NUMERIC(12,2),
	threshold_amount NUMERIC(12,2),
	lower_tier_fee NUMERIC(12,2),
	upper_tier_fee NUMERIC(12,2),
	active_from TIMESTAMP WITH TIME ZONE NOT NULL,
	active_until TIMESTAMP WITH TIME ZONE NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT fk_fee_rule_service_biller
		FOREIGN KEY (service_id, biller_id)
		REFERENCES biller_service (id, biller_id),
	CONSTRAINT ck_fee_rule_type
		CHECK (rule_type IN ('FIXED', 'PERCENTAGE', 'TIERED')),
	CONSTRAINT ck_fee_rule_effective_window
		CHECK (active_from < active_until),
	CONSTRAINT ex_fee_rule_service_effective
		EXCLUDE USING gist (
			service_id WITH =,
			tstzrange(active_from, active_until, '[)') WITH &&
		) WHERE (active),
	CONSTRAINT ck_fee_rule_values
		CHECK (
			(rule_type = 'FIXED'
				AND fixed_amount IS NOT NULL AND fixed_amount >= 0
				AND percentage_rate IS NULL AND minimum_fee IS NULL
				AND threshold_amount IS NULL AND lower_tier_fee IS NULL
				AND upper_tier_fee IS NULL)
			OR (rule_type = 'PERCENTAGE'
				AND fixed_amount IS NULL
				AND percentage_rate IS NOT NULL
				AND percentage_rate >= 0 AND percentage_rate <= 1
				AND minimum_fee IS NOT NULL AND minimum_fee >= 0
				AND threshold_amount IS NULL AND lower_tier_fee IS NULL
				AND upper_tier_fee IS NULL)
			OR (rule_type = 'TIERED'
				AND fixed_amount IS NULL AND percentage_rate IS NULL
				AND minimum_fee IS NULL
				AND threshold_amount IS NOT NULL AND threshold_amount >= 0
				AND lower_tier_fee IS NOT NULL AND lower_tier_fee >= 0
				AND upper_tier_fee IS NOT NULL AND upper_tier_fee >= 0)
		)
);

CREATE INDEX idx_fee_rule_effective_service
	ON fee_rule (service_id, active_from, active_until) WHERE active;

CREATE TABLE promotion (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	biller_id UUID NOT NULL,
	starts_at TIMESTAMP WITH TIME ZONE NOT NULL,
	ends_at TIMESTAMP WITH TIME ZONE NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT fk_promotion_biller
		FOREIGN KEY (biller_id) REFERENCES biller (id),
	CONSTRAINT ck_promotion_effective_window CHECK (starts_at < ends_at),
	CONSTRAINT ex_promotion_biller_effective
		EXCLUDE USING gist (
			biller_id WITH =,
			tstzrange(starts_at, ends_at, '[)') WITH &&
		) WHERE (active)
);

CREATE INDEX idx_promotion_effective_biller
	ON promotion (biller_id, starts_at, ends_at) WHERE active;

CREATE TABLE limit_rule (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	verification_level VARCHAR(30) NOT NULL,
	daily_limit NUMERIC(12,2) NOT NULL,
	minimum_payment NUMERIC(12,2) NOT NULL,
	maximum_payment NUMERIC(12,2) NOT NULL,
	active_from TIMESTAMP WITH TIME ZONE NOT NULL,
	active_until TIMESTAMP WITH TIME ZONE NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT ck_limit_rule_level
		CHECK (verification_level IN ('BASIC', 'VERIFIED')),
	CONSTRAINT ck_limit_rule_values
		CHECK (daily_limit > 0 AND minimum_payment >= 0
			AND maximum_payment >= minimum_payment),
	CONSTRAINT ck_limit_rule_effective_window
		CHECK (active_from < active_until),
	CONSTRAINT ex_limit_rule_level_effective
		EXCLUDE USING gist (
			verification_level WITH =,
			tstzrange(active_from, active_until, '[)') WITH &&
		) WHERE (active)
);

CREATE INDEX idx_limit_rule_effective_level
	ON limit_rule (verification_level, active_from, active_until) WHERE active;
