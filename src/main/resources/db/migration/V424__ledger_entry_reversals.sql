ALTER TABLE ledger_entry ADD COLUMN reversal_of_entry_id UUID;

ALTER TABLE ledger_entry ADD CONSTRAINT fk_ledger_entry_reversal_source
	FOREIGN KEY (reversal_of_entry_id) REFERENCES ledger_entry(ledger_entry_id);

ALTER TABLE ledger_entry ADD CONSTRAINT uk_ledger_entry_reversal_source
	UNIQUE (reversal_of_entry_id);

ALTER TABLE ledger_entry ADD CONSTRAINT ck_ledger_entry_reversal_reference
	CHECK ((entry_type = 'REVERSAL' AND reversal_of_entry_id IS NOT NULL)
		OR (entry_type <> 'REVERSAL' AND reversal_of_entry_id IS NULL));
