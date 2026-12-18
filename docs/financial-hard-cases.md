# Financial hard-case verification

`PostgresFinancialHardCasesTests` exercises the eight cases in section 2.7 of the project brief.
The test suite uses Flyway on a disposable PostgreSQL database, the real payment execution,
wallet, ledger, audit, notification and reconciliation components, and local HTTP mock billers.

| Brief case | Integrated coverage |
| --- | --- |
| 1. Duplicate payment | `duplicateRequestMakesOneRealHoldAndOneBillerSubmission` |
| 2. Slow ElectroCo | `slowBillerLeavesRealFundsHeldAndPaymentUnknown` |
| 3. AquaCo refusal | `aquaRefusalReleasesFundsAndNotifiesCustomer` |
| 4. Competing payments | `concurrentDistinctPaymentsCannotOverdrawTheRealWallet` |
| 5. SMS outage | `smsOutageDoesNotUndoPaymentAndRetriesBecomeUndelivered` |
| 6. Duplicate TopUpNet callback | `duplicateAuthenticatedTopUpNetCallbackCapturesOnlyOnce` |
| 7. Conflicting settlement | `settledFileForRefundedPaymentCreatesReconciliationDifference` |
| 8. New biller | `addingAnotherBillerAdapterDoesNotChangePaymentOrWalletLogic` |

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
