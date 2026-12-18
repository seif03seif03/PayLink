CREATE TABLE wallet (
	wallet_id UUID PRIMARY KEY,
	owner_user_id UUID UNIQUE,
	wallet_type VARCHAR(20) NOT NULL,
	currency CHAR(3) NOT NULL DEFAULT 'EGP',
	wallet_code VARCHAR(40) UNIQUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	CONSTRAINT fk_wallet_owner FOREIGN KEY (owner_user_id)
		REFERENCES user_account(user_id),
	CONSTRAINT ck_wallet_type CHECK (wallet_type IN ('CUSTOMER', 'AGENT', 'SYSTEM')),
	CONSTRAINT ck_wallet_owner_type CHECK
		((wallet_type = 'SYSTEM' AND owner_user_id IS NULL)
		OR (wallet_type IN ('CUSTOMER', 'AGENT') AND owner_user_id IS NOT NULL)),
	CONSTRAINT ck_wallet_system_code CHECK
		((wallet_type = 'SYSTEM' AND wallet_code IS NOT NULL)
		OR (wallet_type IN ('CUSTOMER', 'AGENT') AND wallet_code IS NULL)),
	CONSTRAINT ck_wallet_currency CHECK (currency = 'EGP')
);

CREATE INDEX idx_wallet_owner_type ON wallet (owner_user_id, wallet_type);

ALTER TABLE ledger_entry ADD CONSTRAINT fk_ledger_entry_wallet
	FOREIGN KEY (wallet_id) REFERENCES wallet(wallet_id);
