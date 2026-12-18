-- Never discard balances that cannot be matched unambiguously to a real account.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM payment_ledger_entry e
        LEFT JOIN user_account a ON a.user_id::text = e.owner_id
        WHERE e.amount <> 0 AND (a.user_id IS NULL OR a.account_type NOT IN ('CUSTOMER', 'AGENT'))
    ) THEN
        RAISE EXCEPTION 'Legacy wallet entries have no matching customer or agent account; reconcile them before migration';
    END IF;
END $$;

ALTER TABLE ledger_entry DROP CONSTRAINT ck_ledger_entry_type;
ALTER TABLE ledger_entry ADD CONSTRAINT ck_ledger_entry_type CHECK (entry_type IN
    ('TOP_UP', 'HOLD', 'CAPTURE', 'RELEASE', 'REFUND', 'PAYLINK_FEE_INCOME',
     'AGENT_COMMISSION', 'AGENT_CASH_TRANSFER', 'REVERSAL', 'BILLER_SETTLEMENT', 'LEGACY_IMPORT'));

INSERT INTO wallet (wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code)
SELECT gen_random_uuid(), a.user_id, a.account_type, 'EGP', COALESCE(MIN(e.created_at), a.created_at), NULL
FROM user_account a LEFT JOIN payment_ledger_entry e ON a.user_id::text = e.owner_id
WHERE a.account_type IN ('CUSTOMER', 'AGENT')
GROUP BY a.user_id, a.account_type, a.created_at
ON CONFLICT (owner_user_id) DO NOTHING;

-- Each original movement retains its ID, time, account, payment and signed amount.
-- The old table remains intact as the source of the original operation IDs.
INSERT INTO ledger_posting_operation (operation_id, fingerprint, actor_account_id, payment_id, reason, created_at)
SELECT 'legacy-entry:' || e.entry_id::text,
       md5(e.entry_id::text) || md5(e.entry_id::text), a.user_id, p.payment_id,
       'Imported legacy wallet movement', e.created_at
FROM payment_ledger_entry e
JOIN user_account a ON a.user_id::text = e.owner_id
LEFT JOIN payment_record p ON p.payment_reference = e.payment_reference
WHERE e.amount <> 0;

INSERT INTO ledger_entry (ledger_entry_id, wallet_id, payment_id, hold_id, bucket, entry_type,
                          signed_amount, currency, created_at, operation_id, reversal_of_entry_id)
SELECT e.entry_id, w.wallet_id, p.payment_id, NULL, e.bucket, 'LEGACY_IMPORT', e.amount,
       'EGP', e.created_at, 'legacy-entry:' || e.entry_id::text, NULL
FROM payment_ledger_entry e
JOIN user_account a ON a.user_id::text = e.owner_id
JOIN wallet w ON w.owner_user_id = a.user_id
LEFT JOIN payment_record p ON p.payment_reference = e.payment_reference
WHERE e.amount <> 0;
