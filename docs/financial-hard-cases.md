# Financial hard-case verification

`PostgresFinancialHardCasesTests` exercises the eight cases in section 2.7 of the project brief.
The test suite uses Flyway on a disposable PostgreSQL database, the real payment execution,
wallet, ledger, audit, notification and reconciliation components, and local HTTP mock billers.

| Brief case | Integrated coverage |
| --- | --- |
| 1. Duplicate payment | Concurrent requests return the same result, make one hold and call the biller once. |
| 2. Slow ElectroCo | A 12-second HTTP response leaves the payment Unknown and the money held. |
| 3. AquaCo refusal | The hold is released, the payment is refunded, and an SMS contains the refusal reason. |
| 4. Competing payments | Two concurrent payments sharing a wallet with funds for one cannot overdraw it. |
| 5. SMS outage | Payment completes despite SMS failure; retries eventually mark the SMS undelivered. |
| 6. Duplicate TopUpNet callback | An authenticated callback and its duplicate cause one capture. |
| 7. Conflicting settlement | A settled file entry for a refunded payment is flagged for support review. |
| 8. New biller | A test-only adapter is registered and completes a payment without changing payment or wallet code. |

The tests seed immutable quotes and mock catalog, fraud, and limit decisions; they do not prove
the inquiry, fraud, or limit modules end to end. The notification provider is mocked; its durable
retry records and payment isolation are real. NewCo is a test adapter, while ElectroCo, AquaCo,
and TopUpNet use their real adapters against local mock HTTP endpoints. This is functional testing,
not a throughput or latency benchmark.

`PostgresCompletePaymentFlowTests` complements these scenarios with an actual customer registration,
simulated card top-up, catalog inquiry, fee calculation, fraud and limit checks, payment execution,
and ledger settlement. It uses the real application modules and a local ElectroCo HTTP mock.

CI starts PostgreSQL 17 and supplies the database environment variables automatically. For a
local run, start an empty **disposable** PostgreSQL database and set the following variables to
its JDBC URL and credentials, then run:

```powershell
$env:PAYLINK_HARD_CASES_DB_URL = "jdbc:postgresql://localhost:5432/paylink_test"
$env:PAYLINK_HARD_CASES_DB_USER = "paylink_test"
$env:PAYLINK_HARD_CASES_DB_PASSWORD = "your-test-password"
.\mvnw.cmd -B '-Dtest=PostgresFinancialHardCasesTests,PostgresCompletePaymentFlowTests' test
```

The suite applies Flyway migrations and writes test accounts, payments, and ledger entries. It is
skipped when `PAYLINK_HARD_CASES_DB_URL` is unset; do not point it at a shared or production database.

## Ledger conservation and interruption checks

New ledger posting groups must balance their internal movements to zero. Top-ups and legacy imports
represent external funding and are excluded from the internal sum; reversals inherit the classification
of their source movement. An internal reversal therefore needs offsetting internal movements. Exact
replays of previously posted operations remain idempotent. This rule does not by itself prove that
external funding was authorized or that all wallet balances remain non-negative: wallet locks,
funding authorization, idempotency and reconciliation remain required.

PostgreSQL integration tests exercise schema validation, concurrent captures, duplicate requests,
concurrent spending, unknown provider outcomes and notification failure. The complete-payment test
also verifies that disabling a service after inquiry produces an idempotent SERVICE_UNAVAILABLE rejection,
records one fraud attempt, consumes the quote and does not move wallet funds. Exact replays return the
same rejection without recording another attempt.
An interrupted submission claim is tested to enter UNKNOWN without resubmitting or releasing funds.
An additional PostgreSQL recovery test verifies the real hold remains after an interrupted claim and
late reconciliation evidence captures it once, including on duplicate evidence. Provider-side
duplicate-prevention guarantees and the operational resolution of indefinitely UNKNOWN
payments must still be verified with each provider and the reconciliation process.
