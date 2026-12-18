-- Run only against the disposable benchmark database after Flyway has migrated it.
\set ON_ERROR_STOP on
BEGIN;
INSERT INTO biller (id,code,name) VALUES ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa','ELECTROCO','Load test');
INSERT INTO biller_service (id,biller_id,service_code,name,min_amount,max_amount)
VALUES ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb','aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa','POWER','Load test',5,10000);
INSERT INTO limit_rule (id,verification_level,daily_limit,minimum_payment,maximum_payment,active_from,active_until)
VALUES (gen_random_uuid(),'BASIC',5000,5,10000,now()-interval '1 day',now()+interval '1 day');
INSERT INTO user_account (user_id,phone,display_name,password_hash,account_type,verification_level,account_status,created_at)
SELECT md5('acct-'||n)::uuid, 'load-'||n, 'Load test', 'fixture-only', 'CUSTOMER','BASIC','ACTIVE',now()
FROM generate_series(1,15000) n;
INSERT INTO wallet (wallet_id,owner_user_id,wallet_type,currency,created_at)
SELECT md5('wallet-'||n)::uuid,md5('acct-'||n)::uuid,'CUSTOMER','EGP',now()
FROM generate_series(1,15000) n;
INSERT INTO ledger_posting_operation (operation_id,fingerprint,actor_account_id,reason,created_at)
SELECT 'fixture-'||n,repeat('0',64),md5('acct-'||n)::uuid,'Benchmark initial funding',now()
FROM generate_series(1,15000) n;
INSERT INTO ledger_entry (ledger_entry_id,wallet_id,bucket,entry_type,signed_amount,currency,created_at,operation_id)
SELECT gen_random_uuid(),md5('wallet-'||n)::uuid,'AVAILABLE','TOP_UP',1000,'EGP',now(),'fixture-'||n
FROM generate_series(1,15000) n;
INSERT INTO quote_snapshot (quote_id,account_id,service_id,biller_code,service_code,customer_input_fingerprint,
  bill_amount,fee_amount,total_amount,fee_rule_reference,created_at,expires_at,provider_inquiry_reference)
SELECT md5('quote-'||n)::uuid,md5('acct-'||n)::uuid,'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
  'ELECTROCO','POWER','b88183d6655047eb9604eae892fbd46dd7c56a029e27552d157020440de736ff',10,1,11,'fixture',now(),now()+interval '2 hours','load-bill'
FROM generate_series(1,15000) n;
COMMIT;
