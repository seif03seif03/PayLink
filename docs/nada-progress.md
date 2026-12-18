# Nada Mostafa — Phase 2 Task Tracker

**Integration note:** GitHub's `develop...feature/nada-phase2` comparison shows no changed commits or files: `develop` contains all commits from the feature branch. Audit migration V418 follows develop migrations V401–V417. Wallet top-up support is in V426. Latest Java 25 Docker `./mvnw -B -o clean verify` passed 275 tests with zero failures/errors; Checkstyle and JaCoCo passed. PostgreSQL 17 accepted V401–V426 and the TOP_UP operation; targeted PostgreSQL wallet concurrency verification passed. Latest local commit: `4add853 test(wallet): verify top-up and PostgreSQL concurrency`.

Approved implementation order: Audit → Accounts → Ledger → Wallet. All four modules' task implementations, tests, and local integration checks are complete. GitHub comparison confirms the feature commits are present on `develop`; no separate module PR is outstanding.

Statuses: NOT STARTED, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTED, REVIEWED, COMPLETED.

## Module 1 — Audit

Existing implementation: AUD-01–03 are implemented, tested, and integrated. The shared `AuditPort` and `AuditRecordCommand` contract matches develop. Migration V418 follows the team's V401–V417 sequence.

### AUD-01 — Define audit record and persistence — COMPLETED
- Scope/deliverable: immutable `AuditRecord`, JPA entity/repository, unique operation ID, and V418 append-only schema with PostgreSQL update/delete trigger. V410 is the original development migration number; V418 is the integrated sequence.
- Acceptance/tests: four domain tests, three H2 persistence tests; full Maven verification passed. PostgreSQL 17 accepted V418 in the V401–V426 migration sequence; append-only behavior was verified against PostgreSQL. Reviewed model/schema mapping and immutability.
- Commit: `0325756 feat(audit): add immutable audit record persistence`.

### AUD-02 — Implement the idempotent AuditPort writer — COMPLETED
- Purpose/scope: implement the frozen `AuditPort.record(AuditRecordCommand)` boundary, validate/map commands into `AuditRecord`, persist transactionally, and make exact operation retries harmless. Reuse AUD-01 storage; do not change Seif's payment/fraud logic.
- Dependencies: AUD-01; shared `AuditPort` and `AuditRecordCommand` contracts integrated into develop.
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

Audit module implementation and integration are complete for AUD-01–03. Audit PR #24 is merged to develop.

## Module 2 — Accounts

Existing implementation: ACC-01–04 are implemented, tested, and integrated. Accounts owns the shared AccountPort implementation; develop provides the AccountSnapshot, AccountStatus, and VerificationLevel contracts.

### ACC-01 — Define account domain and persistence — COMPLETED
- Purpose/scope: customer/agent types, BASIC/VERIFIED level, active/blocked/closed status, phone uniqueness, profile fields, persistence and initial schema.
- Dependencies: Audit module integrated into `develop`; shared AccountPort/schema conventions aligned.
- Expected behavior/tests: valid and invalid states, phone uniqueness, field validation, status invariants, persistence round trip; TDD begins with missing domain/entity tests.
- Acceptance/deliverable: model and schema satisfy FR-1/2 and public snapshot needs without including credential secrets in snapshots.
- Likely files: `accounts/domain`, `accounts/infrastructure`, migration, focused tests. Complexity Medium; risk migration sequence/security boundaries.

### ACC-02 — Register customers and agents — COMPLETED
- Purpose/scope: registration application service and approved API boundary; initialize account BASIC and coordinate creation without duplicating wallet behavior.
- Dependencies: ACC-01; Wallet creation contract must be agreed but Wallet implementation remains later in order.
- Expected behavior/tests: valid customer/agent registration, duplicate phone, invalid fields, atomic audit; hashed credential integration must use approved auth infrastructure.
- Acceptance/deliverable: account created once, BASIC, duplicate rejected, audit failure rolls back; no wallet implementation in this task.
- Likely files: account application/API/adapter and unit/integration tests. Complexity High; risk missing auth integration contract.

### ACC-03 — Implement profile and verification decisions — COMPLETED
- Purpose/scope: profile updates, simulated verification request, admin approval/rejection and status/level transition.
- Dependencies: ACC-01, ACC-02, AuditPort.
- Expected behavior/tests: BASIC to VERIFIED only on approval; rejection leaves BASIC; invalid/repeat decisions and invalid profile values handled; every admin decision audited.
- Acceptance/deliverable: approved status and limit-facing verification snapshot are queryable; audit write shares transaction.
- Likely files: account service/API and tests. Complexity Medium; risk role authorization contract.

### ACC-04 — Implement account blocking and public status port — COMPLETED
- Purpose/scope: support block/unblock with mandatory reason and implement agreed AccountPort lookup/block methods.
- Dependencies: ACC-01, ACC-03, AuditPort; approved shared contract.
- Expected behavior/tests: active/blocked/closed lookups, temporary expiry, repeat transitions, required reason, unauthorized access, audit failure rollback.
- Acceptance/deliverable: Fraud/Payment modules can query status only through the frozen port; in-flight payments are not cancelled.
- Likely files: account application/infrastructure/contract adapter and tests. Complexity High; risk contract/API mismatch.

Accounts module DoD: ACC-01–04 implementation, registration/verification/block flows, port tests, and integration are complete.

## Module 3 — Ledger

Existing implementation: LED-01–04 are implemented, tested, and integrated. Ledger uses signed immutable entries and derives balances from entry history.

### LED-01 — Define immutable ledger entry and schema — COMPLETED
- Purpose/scope: exact-decimal signed amounts, type, wallet reference, operation/payment metadata, timestamp and append-only persistence.
- Dependencies: Audit integrated; migration naming and financial-entry contract aligned.
- Expected behavior/tests: positive/negative entries, zero/scale rules, required references, persistence mapping, duplicate constraints, update/delete refusal.
- Acceptance/deliverable: schema/model preserve exact EGP cents and original entries cannot be edited/deleted.
- Likely files: `ledger/domain`, `ledger/infrastructure`, migration and tests. Complexity Medium; risk accounting sign convention.

### LED-02 — Implement idempotent ledger posting — COMPLETED
- Purpose/scope: posting service/repository and operation-ID protection; write audit record in the same transaction.
- Dependencies: LED-01, AUD-02, agreed wallet operation metadata.
- Expected behavior/tests: first posting appends; identical retry is harmless; conflicting reuse fails; invalid amount and repository/audit failure roll back.
- Acceptance/deliverable: posted entries are immutable, auditable, and at most once per operation.
- Likely files: ledger application/infrastructure and tests. Complexity High; risk transactional guarantees across JPA adapters.

### LED-03 — Derive available and held balances — COMPLETED
- Purpose/scope: calculate buckets by summing signed entries; no stored balance overwrite.
- Dependencies: LED-02.
- Expected behavior/tests: empty wallet, credits/debits, hold/release/capture pairings, exact sums, pagination/order and inconsistent references.
- Acceptance/deliverable: queries reconcile to immutable entry history with exact decimal arithmetic.
- Likely files: ledger query service/repository and tests. Complexity Medium; risk bucket sign semantics.

### LED-04 — Add compensating entries — COMPLETED
- Purpose/scope: reverse/correct a posting by adding linked opposite entry, never editing source.
- Dependencies: LED-02, LED-03.
- Expected behavior/tests: valid reversal, duplicate reversal, wrong source, amount mismatch and audit failure.
- Acceptance/deliverable: source remains unchanged and reversal is traceable and idempotent.
- Likely files: ledger application/domain/repository and tests. Complexity Medium; risk refund ownership belongs to payment/support flow.

Ledger module DoD: LED-01–04 implementation, financial invariants, regression verification, and integration are complete.

## Module 4 — Wallet

Existing implementation: WAL-01–05 are implemented, tested, and integrated. Wallet operations use idempotent commands and Ledger-derived balances.

### WAL-01 — Create wallet and account association — COMPLETED
- Purpose/scope: customer/agent wallet model and one-to-one account association; create empty wallet through an approved registration integration point.
- Dependencies: Accounts and Ledger integrated; WalletPort shape aligned.
- Expected behavior/tests: customer/agent creation, uniqueness, initial zero balance, invalid/missing account.
- Acceptance/deliverable: one wallet per eligible account and no wallet balance columns.
- Likely files: wallet domain/infrastructure/migration/tests. Complexity Medium; risk cross-module transaction boundary.

### WAL-02 — Implement balance queries — COMPLETED
- Purpose/scope: implement WalletPort balance query as a facade over Ledger available/held calculations.
- Dependencies: WAL-01, LED-03, AccountPort.
- Expected behavior/tests: empty wallet, available/held values, wrong account, ledger errors, history access constraints.
- Acceptance/deliverable: port results exactly reflect ledger-derived balances.
- Likely files: wallet application/adapter/tests. Complexity Medium; risk duplicate balance arithmetic.

### WAL-03 — Implement hold, release, and capture — COMPLETED
- Purpose/scope: implement approved WalletPort commands with operation IDs; reserve quote total and post debit/hold/fee/commission allocations through Ledger.
- Dependencies: WAL-01, WAL-02, LED-02/03, AUD-02, frozen command contracts.
- Expected behavior/tests: insufficient funds, exact retry, conflicting operation reuse, repeat release/capture, release once, concurrent holds, rollback, agent commission and zero-fee cases.
- Acceptance/deliverable: atomic, idempotent operations; no negative available balance; ledger is source of truth.
- Likely files: wallet application/infrastructure and integration tests. Complexity High; risk lock ordering and shared transaction semantics.

### WAL-04 — Implement top-up and agent cash — COMPLETED
- Purpose/scope: simulated card authorization boundary and atomic agent debit/customer credit operation; Wallet coordinates Ledger only.
- Dependencies: WAL-01, LED-02, AUD-02; gateway/agent-cash contract approval.
- Expected behavior/tests: approved/declined card, invalid amount, idempotency, insufficient agent funds, both sides commit or roll back.
- Acceptance/deliverable: no balance mutation outside ledger; simulated gateway failure creates no money entry.
- Likely files: wallet application/API adapter and tests. Complexity High; risk duplicated Seif payment logic.

### WAL-05 — Verify concurrency and port integration — COMPLETED
- Purpose/scope: database-backed concurrent-operation tests and final WalletPort contract conformance.
- Dependencies: WAL-03, WAL-04.
- Expected behavior/tests: racing holds/spends, retries, DB failures, final ledger/balance reconciliation on PostgreSQL 17.
- Acceptance/deliverable: invariants hold under concurrency and relevant H2/Postgres regression suites pass.
- Likely files: wallet integration tests/config only. Complexity High; risk environment-specific isolation/locking.

Wallet module DoD: WAL-01–05 implementation, WalletPort conformance, concurrency checks, regression verification, and integration are complete.
