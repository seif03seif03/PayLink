# Nada Mostafa — Phase 2 Task Tracker

Approved implementation order: Audit → Accounts → Ledger → Wallet. At Nada’s repeated direction, Accounts is proceeding before Audit’s develop merge; the Audit PR and integration gate remain pending. Work remains one module and one task at a time. Each task uses TDD; mark COMPLETED only after RED/GREEN evidence, regression tests, acceptance review, and required integration gates. The branch now includes the latest develop merge; Audit migration is V418 after develop migrations V401–V417.

Statuses: NOT STARTED, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTED, REVIEWED, COMPLETED.

## Module 1 — Audit

Existing implementation: AUD-01–03 are implemented and committed locally. The Audit PR and develop integration remain pending. The shared `AuditPort` and `AuditRecordCommand` contracts now match current develop. Migration V418 follows the team's V401–V417 Phase 2 sequence.

### AUD-01 — Define audit record and persistence — COMPLETED
- Scope/deliverable: immutable `AuditRecord`, JPA entity/repository, unique operation ID, and V418 append-only schema with PostgreSQL update/delete trigger.
- Acceptance/tests: four domain tests, three H2 persistence tests; full Maven verification (9 tests) passed. The original V410 schema was applied to PostgreSQL 17 and UPDATE/DELETE were rejected. To coexist with current develop, the same schema is now V418; fresh PostgreSQL verification of V418 remains pending.
- Commit: `0325756 feat(audit): add immutable audit record persistence`.

### AUD-02 — Implement the idempotent AuditPort writer — COMPLETED
- Purpose/scope: implement the frozen `AuditPort.record(AuditRecordCommand)` boundary, validate/map commands into `AuditRecord`, persist transactionally, and make exact operation retries harmless. Reuse AUD-01 storage; do not change Seif's payment/fraud logic.
- Dependencies: AUD-01; current `develop` shared `AuditPort`, `AuditRecordCommand` contracts.
- Expected behavior/edge cases: first valid command appends; an exact replay with the same operation ID and payload is a no-op; reusing an operation ID with different data fails clearly; missing action/reason/time/operation ID is rejected; repository failures propagate so the surrounding REQUIRED transaction can roll back.
- TDD: RED tests for absent port/service, exact replay, conflicting replay, invalid input, and persistence failure; GREEN implements minimum adapter/service; refactor to keep mapping and persistence boundary small.
- Regression/integration: AUD-01 domain and H2 persistence suites; transaction test confirms a writer joins an existing transaction and a caller rollback removes the audit row.
- Acceptance/deliverable: contract implementation compiles against agreed shared types; idempotent and conflict behavior is covered; no swallowed failures; Checkstyle clean.
- Likely files: `src/main/java/com/paylink/contracts/audit/*`, `src/main/java/com/paylink/audit/application/*`, `src/main/java/com/paylink/audit/infrastructure/*`, `src/test/java/com/paylink/audit/*`.
- Complexity: Medium. Risk: the shared contract is on a teammate branch rather than `develop`; preserve its public signatures and coordinate integration order.
- TDD evidence: `AuditRecordWriterTests` first failed to compile because contract types, store port, writer, and conflict exception were absent; after implementation, 5 writer tests and 6 persistence tests pass. Full `mvnw -B verify`: 17 tests passed, no failures/errors; Checkstyle clean.

### AUD-03 — Add audit lookup and transactional integration checks — COMPLETED
- Purpose/scope: support the requirements' read-only audit review by date, actor, and payment, with stable chronological ordering; verify write failure participates in the caller's transaction.
- Dependencies: AUD-02.
- Expected behavior/edge cases: filters work independently and in combination; system records with no actor/payment remain queryable by time; empty results return empty collections; ties have deterministic ordering.
- TDD: RED query tests failed to compile because `AuditRecordFinder` and `AuditRecordQuery` did not exist; GREEN adds a read-only finder and filtered repository query. Tests cover inclusive/exclusive date boundaries, actor/payment filters, deterministic order, system records with no actor/payment, empty results, and invalid time ranges. The AUD-02 persistence suite also proves caller rollback removes the audit row.
- Refactor/regression: keep persistence entities internal; rerun AUD-01/AUD-02 suites and full verify.
- Acceptance/deliverable: read-only results expose domain records, never entities; transaction and query tests pass; reviewer checks authorized fields and sensitive-data exclusion. Full `mvnw -B verify`: 21 tests passed, no failures/errors; Checkstyle clean.
- Likely files: audit query DTO/service/repository and `src/test/java/com/paylink/audit/*`.
- Complexity: Medium. Risk: avoid exposing sensitive state snapshots or creating consumer-specific audit logic.

Audit module implementation, tests, and review are complete for AUD-01–03. The module is awaiting its Audit-only PR to `develop`, Nada's merge approval, and verified develop integration. Nada explicitly directed Accounts to proceed while that gate remains pending.

## Module 2 — Accounts

Existing implementation: ACC-01 is completed in commit `4378127`. Current develop supplies the frozen AccountPort, AccountSnapshot, AccountStatus and VerificationLevel contracts, plus authentication authorization infrastructure. Registration, verification decisions, and public status behavior remain in later Accounts tasks.

### ACC-01 — Define account domain and persistence — COMPLETED
- Purpose/scope: Customer, Agent, and Staff types with Admin/Support roles; BASIC/VERIFIED level; ACTIVE/BLOCKED/CLOSED status and optional block expiry; phone uniqueness; profile and password-hash persistence; initial schema.
- Dependencies: current develop merged locally; contracts in `com.paylink.contracts.account`; AuditPort available for later tasks.
- Expected behavior/tests: new customer/agent/staff defaults, required field and length validation, staff-role invariants, block-expiry/status invariant, password-hash redaction in diagnostics, phone uniqueness, JPA round-trip, V419 migration ordering and SQL checks.
- TDD: RED confirmed as compilation errors for missing `UserAccount`, `AccountType`, entity/repository; GREEN adds immutable domain aggregate, staff role, JPA mapping, V419 and tests.
- Acceptance/deliverable: model and schema satisfy account identity needs; staff authorization role is explicit; exact phone is unique; credentials are never included in `toString`; persistence returns equal domain state.
- Likely files: `src/main/java/com/paylink/account/domain/*`, `src/main/java/com/paylink/account/infrastructure/*`, `V419__accounts.sql`, and `src/test/java/com/paylink/account/*`. Complexity Medium; risk password-hash exposure, schema ordering and migration parity.
- TDD evidence: first run failed to compile because account domain and persistence types were missing. The minimum model, JPA mapping and V419 migration followed. Seven domain, three H2 persistence, and two migration tests pass; Checkstyle clean. Fresh PostgreSQL 17 accepted all 19 migration SQL files in version order; `user_account` exists and the database rejects STAFF without a role.
- Regression/review: `./mvnw -B clean verify` on Java 25 passed 197 tests, zero failures/errors, Checkstyle clean, JaCoCo coverage checks met. Reviewed account field/database lengths, customer/agent/staff role invariants, status expiry invariant, unique phone constraint, and secret-safe `toString`.
- Commit: `4378127 feat(accounts): add account model and persistence`.

### ACC-02 — Register customers and agents — BLOCKED
- Purpose/scope: registration application service and approved API boundary; initialize account BASIC and coordinate creation without duplicating wallet behavior.
- Dependencies: ACC-01; an agreed wallet-provisioning integration contract is missing. Existing `WalletPort` has balance/hold/capture/release but no create/open operation. US-01 requires account, empty wallet and audit to commit or roll back atomically.
- Expected behavior/tests: valid customer/agent registration, duplicate phone, invalid fields, atomic audit; hashed credential integration must use approved auth infrastructure.
- Acceptance/deliverable: account created once, BASIC, duplicate rejected, wallet initialized through the Wallet-owned contract, audit failure rolls back; no Wallet business logic in this task.
- Likely files: account application/API/adapter and unit/integration tests. Complexity High; risk missing auth and wallet provisioning contracts.
- Blocker/recommendation: define a Wallet-owned `WalletProvisioningPort.openWallet(accountId, accountType)` operation and implement its adapter in WAL-01, or agree on a transactional account-created event contract with Ahmed. Registration must call/publish through an agreed synchronous transaction boundary; do not invent a cross-module call.

### ACC-03 — Implement profile and verification decisions — NOT STARTED
- Purpose/scope: profile updates, simulated verification request, admin approval/rejection and status/level transition.
- Dependencies: ACC-01, ACC-02, AuditPort.
- Expected behavior/tests: BASIC to VERIFIED only on approval; rejection leaves BASIC; invalid/repeat decisions and invalid profile values handled; every admin decision audited.
- Acceptance/deliverable: approved status and limit-facing verification snapshot are queryable; audit write shares transaction.
- Likely files: account service/API and tests. Complexity Medium; risk role authorization contract.

### ACC-04 — Implement account blocking and public status port — NOT STARTED
- Purpose/scope: support block/unblock with mandatory reason and implement agreed AccountPort lookup/block methods.
- Dependencies: ACC-01, ACC-03, AuditPort; approved shared contract.
- Expected behavior/tests: active/blocked/closed lookups, temporary expiry, repeat transitions, required reason, unauthorized access, audit failure rollback.
- Acceptance/deliverable: Fraud/Payment modules can query status only through the frozen port; in-flight payments are not cancelled.
- Likely files: account application/infrastructure/contract adapter and tests. Complexity High; risk contract/API mismatch.

Accounts module DoD: ACC-01–04 complete; registration/verification/block flows and port tested; full relevant verification and review done; Accounts-only PR to develop; approval and successful integration precede Ledger.

## Module 3 — Ledger

Existing implementation: no ledger code on `develop`/Nada branch. Design requires signed immutable entries and balances derived from entries. Ledger precedes Wallet because wallet operations depend on posting and balance calculations.

### LED-01 — Define immutable ledger entry and schema — NOT STARTED
- Purpose/scope: exact-decimal signed amounts, type, wallet reference, operation/payment metadata, timestamp and append-only persistence.
- Dependencies: Audit integrated; migration naming and financial-entry contract aligned.
- Expected behavior/tests: positive/negative entries, zero/scale rules, required references, persistence mapping, duplicate constraints, update/delete refusal.
- Acceptance/deliverable: schema/model preserve exact EGP cents and original entries cannot be edited/deleted.
- Likely files: `ledger/domain`, `ledger/infrastructure`, migration and tests. Complexity Medium; risk accounting sign convention.

### LED-02 — Implement idempotent ledger posting — NOT STARTED
- Purpose/scope: posting service/repository and operation-ID protection; write audit record in the same transaction.
- Dependencies: LED-01, AUD-02, agreed wallet operation metadata.
- Expected behavior/tests: first posting appends; identical retry is harmless; conflicting reuse fails; invalid amount and repository/audit failure roll back.
- Acceptance/deliverable: posted entries are immutable, auditable, and at most once per operation.
- Likely files: ledger application/infrastructure and tests. Complexity High; risk transactional guarantees across JPA adapters.

### LED-03 — Derive available and held balances — NOT STARTED
- Purpose/scope: calculate buckets by summing signed entries; no stored balance overwrite.
- Dependencies: LED-02.
- Expected behavior/tests: empty wallet, credits/debits, hold/release/capture pairings, exact sums, pagination/order and inconsistent references.
- Acceptance/deliverable: queries reconcile to immutable entry history with exact decimal arithmetic.
- Likely files: ledger query service/repository and tests. Complexity Medium; risk bucket sign semantics.

### LED-04 — Add compensating entries — NOT STARTED
- Purpose/scope: reverse/correct a posting by adding linked opposite entry, never editing source.
- Dependencies: LED-02, LED-03.
- Expected behavior/tests: valid reversal, duplicate reversal, wrong source, amount mismatch and audit failure.
- Acceptance/deliverable: source remains unchanged and reversal is traceable and idempotent.
- Likely files: ledger application/domain/repository and tests. Complexity Medium; risk refund ownership belongs to payment/support flow.

Ledger module DoD: LED-01–04 complete; financial invariants and regressions pass; review/docs/commits complete; Ledger-only PR to develop; approval and verified integration precede Wallet.

## Module 4 — Wallet

Existing implementation: no wallet code on `develop`/Nada branch. The proposed `WalletPort` contract requires idempotent hold/capture/release; balances come from Ledger. Wallet follows successful Ledger integration.

### WAL-01 — Create wallet and account association — NOT STARTED
- Purpose/scope: customer/agent wallet model and one-to-one account association; create empty wallet through an approved registration integration point.
- Dependencies: Accounts and Ledger integrated; WalletPort shape aligned.
- Expected behavior/tests: customer/agent creation, uniqueness, initial zero balance, invalid/missing account.
- Acceptance/deliverable: one wallet per eligible account and no wallet balance columns.
- Likely files: wallet domain/infrastructure/migration/tests. Complexity Medium; risk cross-module transaction boundary.

### WAL-02 — Implement balance queries — NOT STARTED
- Purpose/scope: implement WalletPort balance query as a facade over Ledger available/held calculations.
- Dependencies: WAL-01, LED-03, AccountPort.
- Expected behavior/tests: empty wallet, available/held values, wrong account, ledger errors, history access constraints.
- Acceptance/deliverable: port results exactly reflect ledger-derived balances.
- Likely files: wallet application/adapter/tests. Complexity Medium; risk duplicate balance arithmetic.

### WAL-03 — Implement hold, release, and capture — NOT STARTED
- Purpose/scope: implement approved WalletPort commands with operation IDs; reserve quote total and post debit/hold/fee/commission allocations through Ledger.
- Dependencies: WAL-01, WAL-02, LED-02/03, AUD-02, frozen command contracts.
- Expected behavior/tests: insufficient funds, exact retry, conflicting operation reuse, repeat release/capture, release once, concurrent holds, rollback, agent commission and zero-fee cases.
- Acceptance/deliverable: atomic, idempotent operations; no negative available balance; ledger is source of truth.
- Likely files: wallet application/infrastructure and integration tests. Complexity High; risk lock ordering and shared transaction semantics.

### WAL-04 — Implement top-up and agent cash — NOT STARTED
- Purpose/scope: simulated card authorization boundary and atomic agent debit/customer credit operation; Wallet coordinates Ledger only.
- Dependencies: WAL-01, LED-02, AUD-02; gateway/agent-cash contract approval.
- Expected behavior/tests: approved/declined card, invalid amount, idempotency, insufficient agent funds, both sides commit or roll back.
- Acceptance/deliverable: no balance mutation outside ledger; simulated gateway failure creates no money entry.
- Likely files: wallet application/API adapter and tests. Complexity High; risk duplicated Seif payment logic.

### WAL-05 — Verify concurrency and port integration — NOT STARTED
- Purpose/scope: database-backed concurrent-operation tests and final WalletPort contract conformance.
- Dependencies: WAL-03, WAL-04.
- Expected behavior/tests: racing holds/spends, retries, DB failures, final ledger/balance reconciliation on PostgreSQL 17.
- Acceptance/deliverable: invariants hold under concurrency and relevant H2/Postgres regression suites pass.
- Likely files: wallet integration tests/config only. Complexity High; risk environment-specific isolation/locking.

Wallet module DoD: WAL-01–05 complete; WalletPort and financial invariants verified; review/docs/commits complete; Wallet-only PR to develop; Nada approves merge; integration confirmed.

