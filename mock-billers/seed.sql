-- Local demonstration data, applied only by the Compose seed service.
INSERT INTO biller (code, name) VALUES
  ('ELECTROCO', 'ElectroCo'), ('AQUACO', 'AquaCo'), ('TOPUPNET', 'TopUpNet')
ON CONFLICT (code) DO NOTHING;

INSERT INTO biller_service (biller_id, service_code, name, min_amount, max_amount)
SELECT id, code || '_DEMO', name || ' demo', 5, 10000 FROM biller
WHERE code IN ('ELECTROCO', 'AQUACO', 'TOPUPNET')
ON CONFLICT (biller_id, service_code) DO NOTHING;

INSERT INTO service_input_field (service_id, field_name, label, data_type, required)
SELECT s.id, 'accountNumber', 'Account number', 'TEXT', true
FROM biller_service s JOIN biller b ON b.id = s.biller_id
WHERE s.service_code = b.code || '_DEMO' AND b.code IN ('ELECTROCO', 'AQUACO', 'TOPUPNET')
ON CONFLICT (service_id, field_name) DO NOTHING;

INSERT INTO fee_rule (service_id, biller_id, rule_type, fixed_amount, active_from, active_until)
SELECT s.id, b.id, 'FIXED', 1, CURRENT_TIMESTAMP - INTERVAL '1 day', '9999-12-31'::timestamptz
FROM biller_service s JOIN biller b ON b.id = s.biller_id
WHERE s.service_code = b.code || '_DEMO' AND b.code IN ('ELECTROCO', 'AQUACO', 'TOPUPNET')
AND NOT EXISTS (SELECT 1 FROM fee_rule f WHERE f.service_id = s.id AND f.active);

INSERT INTO limit_rule (verification_level, daily_limit, minimum_payment, maximum_payment, active_from, active_until)
SELECT level, 10000, 5, 10000, CURRENT_TIMESTAMP - INTERVAL '1 day', '9999-12-31'::timestamptz
FROM (VALUES ('BASIC'), ('VERIFIED')) AS levels(level)
WHERE NOT EXISTS (SELECT 1 FROM limit_rule l WHERE l.verification_level = level AND l.active);
