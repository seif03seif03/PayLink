CREATE TABLE user_account (
	user_id UUID PRIMARY KEY,
	phone VARCHAR(32) NOT NULL UNIQUE,
	display_name VARCHAR(100) NOT NULL,
	password_hash VARCHAR(255) NOT NULL,
	account_type VARCHAR(20) NOT NULL,
	staff_role VARCHAR(20),
	verification_level VARCHAR(20) NOT NULL,
	account_status VARCHAR(20) NOT NULL,
	blocked_until TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT ck_user_account_type
		CHECK (account_type IN ('CUSTOMER', 'AGENT', 'STAFF')),
	CONSTRAINT ck_user_account_staff_role
		CHECK ((account_type = 'STAFF' AND staff_role IS NOT NULL
				AND staff_role IN ('ADMIN', 'SUPPORT'))
			OR (account_type <> 'STAFF' AND staff_role IS NULL)),
	CONSTRAINT ck_user_account_verification_level
		CHECK (verification_level IN ('BASIC', 'VERIFIED')),
	CONSTRAINT ck_user_account_status
		CHECK (account_status IN ('ACTIVE', 'BLOCKED', 'CLOSED')),
	CONSTRAINT ck_user_account_blocked_until
		CHECK (account_status = 'BLOCKED' OR blocked_until IS NULL)
);
