CREATE TABLE wallet_payment_reference (payment_id UUID PRIMARY KEY);
INSERT INTO wallet_payment_reference SELECT payment_id FROM payment_record
UNION SELECT payment_id FROM payment_execution;
ALTER TABLE payment_wallet_operation DROP CONSTRAINT fk_wallet_operation_payment;
ALTER TABLE ledger_entry DROP CONSTRAINT fk_ledger_entry_payment;
ALTER TABLE ledger_posting_operation DROP CONSTRAINT fk_ledger_posting_payment;
ALTER TABLE payment_wallet_operation ADD CONSTRAINT fk_wallet_operation_payment
    FOREIGN KEY (payment_id) REFERENCES wallet_payment_reference(payment_id);
ALTER TABLE ledger_entry ADD CONSTRAINT fk_ledger_entry_payment
    FOREIGN KEY (payment_id) REFERENCES wallet_payment_reference(payment_id);
ALTER TABLE ledger_posting_operation ADD CONSTRAINT fk_ledger_posting_payment
    FOREIGN KEY (payment_id) REFERENCES wallet_payment_reference(payment_id);
