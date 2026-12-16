CREATE TABLE biller (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	code VARCHAR(100) NOT NULL,
	name VARCHAR(255) NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT uk_biller_code UNIQUE (code)
);

CREATE TABLE biller_service (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	biller_id UUID NOT NULL,
	service_code VARCHAR(100) NOT NULL,
	name VARCHAR(255) NOT NULL,
	min_amount NUMERIC(12,2) NOT NULL,
	max_amount NUMERIC(12,2) NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT fk_biller_service_biller
		FOREIGN KEY (biller_id) REFERENCES biller (id),
	CONSTRAINT uk_biller_service_code
		UNIQUE (biller_id, service_code),
	CONSTRAINT ck_biller_service_amount_range
		CHECK (min_amount <= max_amount)
);

CREATE TABLE service_input_field (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	service_id UUID NOT NULL,
	field_name VARCHAR(100) NOT NULL,
	label VARCHAR(255) NOT NULL,
	data_type VARCHAR(20) NOT NULL,
	required BOOLEAN NOT NULL DEFAULT FALSE,
	regex VARCHAR(500),
	min_length INTEGER,
	max_length INTEGER,
	min_value NUMERIC(12,2),
	max_value NUMERIC(12,2),
	display_order INTEGER NOT NULL DEFAULT 0,
	CONSTRAINT fk_service_input_field_service
		FOREIGN KEY (service_id) REFERENCES biller_service (id)
		ON DELETE CASCADE,
	CONSTRAINT uk_service_input_field_name
		UNIQUE (service_id, field_name),
	CONSTRAINT ck_service_input_field_length_range
		CHECK (min_length IS NULL OR max_length IS NULL OR min_length <= max_length),
	CONSTRAINT ck_service_input_field_min_length
		CHECK (min_length IS NULL OR min_length >= 0),
	CONSTRAINT ck_service_input_field_max_length
		CHECK (max_length IS NULL OR max_length >= 0),
	CONSTRAINT ck_service_input_field_value_range
		CHECK (min_value IS NULL OR max_value IS NULL OR min_value <= max_value)
);

CREATE INDEX idx_biller_active ON biller (active);
CREATE INDEX idx_biller_service_biller_active
	ON biller_service (biller_id, active);
