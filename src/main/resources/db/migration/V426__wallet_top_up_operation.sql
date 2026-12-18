ALTER TABLE payment_wallet_operation
	DROP CONSTRAINT ck_wallet_operation_type;

ALTER TABLE payment_wallet_operation
	ADD CONSTRAINT ck_wallet_operation_type CHECK (operation_type IN
		('HOLD', 'CAPTURE', 'RELEASE', 'AGENT_CASH_TRANSFER', 'TOP_UP'));
