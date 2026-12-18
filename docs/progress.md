# Nada Mostafa — Phase 2 Task Tracker

Approved implementation order: Audit → Accounts → Ledger → Wallet. Audit PR #24 is merged into develop, and the latest develop baseline is integrated on this branch. Work remains one module and one task at a time. Each task uses TDD; mark COMPLETED only after RED/GREEN evidence, regression tests, acceptance review, and required integration gates. Audit migration is V418 after develop migrations V401–V417.

Statuses: NOT STARTED, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTED, REVIEWED, COMPLETED.

Verification environment: host PowerShell has no Java executable on `PATH`. Docker Desktop is running at `D:\Docker`, and the Java 25 image is cached. A full Maven run reported 227 passing tests from the prior source snapshot, but it stalled before exiting; a focused run of the latest Wallet changes did not reach compilation. Do not mark Ledger/Wallet tasks tested until a fresh run completes.

## Module 1 — Audit

Existing implementation: AUD-01–03 are implemented and committed locally. Audit PR #24 is merged into develop; AUD-01–03 implementation and tests are complete. The shared `AuditPort` and `AuditRecordCommand` contracts now match current develop. Migration V418 follows the team's V401–V417 Phase 2 sequence.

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

Audit module implementation, tests, and review are complete for AUD-01–03. Audit PR #24 is merged to `develop`; full regression verification on the merged branch passed 199 tests, with zero failures, Checkstyle clean, and JaCoCo checks met.

## Module 2 — Accounts

Existing implementation: ACC-01–04 are implemented and reviewed locally (ACC-01 in commit `4378127`; ACC-02–04 are pending a module-level commit/PR). The shared AccountPort is implemented by Accounts; develop contracts provide AccountSnapshot, AccountStatus, and VerificationLevel.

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

### ACC-02 — Register customers — REVIEWED
- Purpose/scope: customer registration service and public API; create a BASIC account, provision its empty wallet through the Wallet-owned port, and write the Audit record in one database transaction.
- Dependencies: ACC-01; Nada approved synchronous `WalletProvisioningPort.openWallet(UUID accountId)`; latest `develop` Audit contracts and implementation.
- Expected behavior/tests: valid customer registration; duplicate phone rejected before provisioning; password is BCrypt-hashed; account, wallet and audit are atomic; wallet/audit failures and outer transaction rollback remove all database writes.
- Acceptance/deliverable: public `POST /api/accounts` returns only the account ID; WalletProvisioningAdapter owns provisioning and shares its idempotent row-creation method with PaymentWalletAdapter; no agent/staff self-registration is exposed.
- TDD evidence: RED test compilation failed because `WalletProvisioningPort`, `UserAccountStore`, registration service, and request types were absent. GREEN added the service/adapter/API and wallet provisioning adapter. Four service tests and four H2 transaction tests pass; tests verify success, duplicate phone, wallet failure, audit failure, and caller rollback. Wallet adapter idempotency test also passes.
- Verification/review: focused Maven run passed 11 tests with zero failures/errors and Checkstyle clean. Full Java 25 `./mvnw -B clean verify` passed 208 tests, zero failures/errors, zero Checkstyle violations, and JaCoCo coverage checks met. Reviewed account-only API exposure, password hashing, shared transaction propagation, and Wallet-owned single-path provisioning.
- Decision: account, wallet, and audit database writes share the service transaction; runtime failures propagate so Spring rolls the transaction back.

### ACC-03 — Profile and verification decisions — REVIEWED
- Scope: authenticated users can update their display name; customers can submit a simulated ID request; admins can review pending requests and approve or reject with a reason.
- Approval upgrades only an active BASIC customer to VERIFIED and audits the admin actor. Rejection leaves the account BASIC and audits the reason. One pending request per account is enforced under a pessimistic account lock; rejected accounts may submit a new request.
- TDD RED/GREEN: test compilation first failed as verification domain, application, and store types were missing. Five focused service tests and six H2 transaction tests pass, covering profile changes, simulated-ID requests, approval, rejection, repeat decisions, audit actor/reason, and rollback when Audit fails. Notifications tests also prove durable deduplication, after-commit delivery, and no delivery after rollback.
- Files: account domain/application/infrastructure/API, account route authorization, V420 verification request migration, generic notification event/store/listener, V421 nullable payment reference migration, and focused tests.
- Verification/review: full Java 25 `./mvnw -B clean verify` passed 218 tests, zero failures/errors, Checkstyle clean, and JaCoCo checks met. V420 account request and V421 notification migrations pass H2 integration. Rejection notices are queued and delivered by Notifications after the decision commits; rollbacks do not notify.
### ACC-04 — Implement account blocking and public status port — REVIEWED
- Scope: implement the frozen `AccountPort.findRequired` and `blockUntil` operations; support staff can view status, block temporarily or indefinitely, and unblock with a mandatory reason and operation ID.
- Behavior: temporary blocks expire at the exact `blockedUntil` boundary and appear ACTIVE to Fraud/Payment. Repeat same-state support actions are no-ops; CLOSED accounts cannot be blocked or reopened. Support actions audit the support UUID; fraud-triggered blocks use a null actor and the supplied attempt operation ID.
- TDD RED/GREEN: service test compilation failed while AccountStatusService and the UserAccount block/unblock domain methods were absent. Six service tests cover snapshot, expiry, system/support blocks, unblocks, no-op repeats, required reason, and audit failure. H2 integration verifies AccountPort reads/writes and transaction rollback; MockMvc checks anonymous 401, customer 403, and support access. Existing Fraud persistence integration remains green.
- Files: AccountPortAdapter, AccountStatusService, UserAccount lifecycle methods, support API/security, test-port wiring, and tests. Blocking does not touch payments or held funds.
- Verification/review: full Java 25 `./mvnw -B clean verify` passed 227 tests, zero failures/errors, Checkstyle clean, and JaCoCo checks met.
Accounts module DoD: ACC-01–04 complete; registration/verification/block flows and port tested; full relevant verification and review done; Accounts-only PR to develop; approval and successful integration precede Ledger.

## Module 3 — Ledger

Existing implementation: payment-specific tables currently store wallet movements, but the standalone Ledger module is now being added. Design requires signed immutable entries and balances derived from entries. Ledger precedes Wallet because wallet operations depend on posting and balance calculations.

### LED-01 — Define immutable ledger entry and schema — IN PROGRESS
- Purpose/scope: exact-decimal signed amounts, type, wallet reference, operation/payment metadata, timestamp and append-only persistence.
- Dependencies: Audit integrated; migration naming and financial-entry contract aligned. User authorized starting Ledger before the Accounts PR; PR creation will happen after all modules are finished.
- Expected behavior/tests: positive/negative entries, zero/scale rules, required references, persistence mapping, duplicate constraints, update/delete refusal.
- Acceptance/deliverable: schema/model preserve exact EGP cents and original entries cannot be edited/deleted.
- Likely files: `ledger/domain`, `ledger/infrastructure`, migration and tests. Complexity Medium; risk accounting sign convention.
- Implementation: added immutable `LedgerEntry` with explicit AVAILABLE/HELD buckets, signed `BigDecimal` amounts normalized to two piaster places, EGP-only currency, required wallet/type/time/operation fields, optional payment and hold references; added JPA mapping/repository and V422 append-only table with payment FK, domain checks, uniqueness, and PostgreSQL update/delete trigger. The wallet FK is deferred until Wallet owns its wallet table in WAL-01.
- Tests written: domain sign/precision/required-field/fixed-EGP cases; JPA round-trip, duplicate key, and immutable mapping; migration sequence and database constraint checks. Current-source RED/GREEN execution is pending because Docker container execution stalled before compilation.
- Verification gate: LED-01 remains IN PROGRESS until the focused Maven tests and PostgreSQL migration checks can run. No module PR will be created until all modules are complete, per user direction.

### LED-02 — Implement idempotent ledger posting — IN PROGRESS
- Purpose/scope: posting service/repository and operation-ID protection; write audit record in the same transaction.
- Dependencies: LED-01, AUD-02, agreed wallet operation metadata.
- Expected behavior/tests: first posting appends; identical retry is harmless; conflicting reuse fails; invalid amount and repository/audit failure roll back.
- Acceptance/deliverable: posted entries are immutable, auditable, and at most once per operation.
- Likely files: ledger application/infrastructure and tests. Complexity High; risk transactional guarantees across JPA adapters.
- Implementation: added neutral `contracts.ledger.LedgerPort` and atomic posting command types; service fingerprints semantic entry data, locks per operation ID, accepts exact replays, rejects conflicting reuse, appends operation+entries, then records Audit within the same transaction. V423 adds operation records/locks and links ledger entries to their posting operation; both operation and entry records are append-only.
- Tests written: service success/replay/conflict/invalid amount/Audit failure plus H2 migration and transaction rollback coverage. Current-source execution is pending because Docker container execution stalled before compilation; no fresh RED/GREEN or rollback result is claimed yet.

### LED-03 — Derive available and held balances — IN PROGRESS
- Purpose/scope: calculate buckets by summing signed entries; no stored balance overwrite.
- Dependencies: LED-02.
- Expected behavior/tests: empty wallet, credits/debits, hold/release/capture pairings, exact sums, pagination/order and inconsistent references.
- Acceptance/deliverable: queries reconcile to immutable entry history with exact decimal arithmetic.
- Likely files: ledger query service/repository and tests. Complexity Medium; risk bucket sign semantics.
- Implementation: added `LedgerQueryPort` contracts for exact available/held balance snapshots and bounded history pages; balances sum signed entries without stored totals and reject a negative reconstructed bucket; history sorts newest-first with UUID tie-break ordering.
- Tests written: empty wallet; hold/capture/release arithmetic; negative-balance integrity; stable pagination; unknown wallet reads; and page parameter limits. Current-source execution remains pending because Docker container execution stalled before compilation.

### LED-04 — Add compensating entries — IN PROGRESS
- Purpose/scope: reverse/correct a posting by adding linked opposite entry, never editing source.
- Dependencies: LED-02, LED-03.
- Expected behavior/tests: valid reversal, duplicate reversal, wrong source, amount mismatch and audit failure.
- Acceptance/deliverable: source remains unchanged and reversal is traceable and idempotent.
- Likely files: ledger application/domain/repository and tests. Complexity Medium; risk refund ownership belongs to payment/support flow.
- Implementation: reversal postings require a source ID, same wallet/bucket/payment/hold, and the exact opposite signed amount. Source rows are locked during validation; the database enforces one reversal per source and a self-reference; the source remains append-only. Reversals use LED-02 operation idempotency and Audit transaction handling.
- Tests written: valid reversal, missing reference, wrong amount, duplicate source reversal, and migration uniqueness/FK constraints. Current-source execution is pending because Docker container execution stalled before compilation.

Ledger module DoD: LED-01–04 implementation, financial invariants, regression verification, and review complete. Per user direction, module PRs are deferred until every module is implemented; Wallet work may proceed before those PRs.

## Module 4 — Wallet

Existing implementation: `PaymentWalletAdapter` provides the current payment wallet operations. Wallet-owned `WalletProvisioningAdapter` implements ACC-02 provisioning and shares its wallet creation operation with payment wallet operations. User authorized continuing into Wallet before creating module PRs; PR creation remains deferred until all modules are finished.

### WAL-01 — Create wallet and account association — IN PROGRESS
- Purpose/scope: customer/agent wallet model and one-to-one account association; create empty wallet through an approved registration integration point.
- Dependencies: Accounts and Ledger integrated; WalletPort shape aligned.
- Expected behavior/tests: customer/agent creation, uniqueness, initial zero balance, invalid/missing account.
- Acceptance/deliverable: one wallet per eligible account and no wallet balance columns.
- Likely files: wallet domain/infrastructure/migration/tests. Complexity Medium; risk cross-module transaction boundary.
- Implementation: added an EGP `Wallet` model with CUSTOMER/AGENT/SYSTEM types, V425 wallet table with unique account ownership and account FK, and Ledger-to-Wallet FK. `AccountSnapshot` now carries account type so `openWallet` validates through the Accounts-owned port; it is idempotent, creates no balance columns, and maintains the legacy payment projection in the same transaction while payment flows move to Ledger.
- Tests written: customer/agent association, duplicate open identity/timestamp, missing/staff/closed account rejection, no balance columns, shared-transaction rollback, V425 constraints and Ledger wallet FK. Current-source execution is pending because Docker container execution stalled before compilation.

### WAL-02 — Implement balance queries — IN PROGRESS
- Purpose/scope: implement WalletPort balance query as a facade over Ledger available/held calculations.
- Dependencies: WAL-01, LED-03, AccountPort.
- Expected behavior/tests: empty wallet, available/held values, wrong account, ledger errors, history access constraints.
- Acceptance/deliverable: port results exactly reflect ledger-derived balances.
- Likely files: wallet application/adapter/tests. Complexity Medium; risk duplicate balance arithmetic.
- Implementation: added account-scoped `WalletQueryPort` and `WalletQueryService`. It resolves ownership through Accounts and the Wallet directory, validates wallet owner/type consistency, delegates balance and history reads to `LedgerQueryPort`, and returns Ledger's exact values without recomputing them. The existing payment adapter remains on its legacy balance path until WAL-03 moves hold/capture/release writes to Ledger, avoiding mixed balance sources.
- Tests written: Ledger balance delegation, history scoping, staff/missing-wallet rejection, and Ledger integrity-error propagation. Current-source execution is pending because Docker container execution stalled before compilation.

### WAL-03 — Implement hold, release, and capture — IN PROGRESS
- Purpose/scope: implement approved WalletPort commands with operation IDs; reserve quote total and post debit/hold/fee/commission allocations through Ledger.
- Dependencies: WAL-01, WAL-02, LED-02/03, AUD-02, frozen command contracts.
- Expected behavior/tests: insufficient funds, exact retry, conflicting operation reuse, repeat release/capture, release once, concurrent holds, rollback, agent commission and zero-fee cases.
- Acceptance/deliverable: atomic, idempotent operations; no negative available balance; ledger is source of truth.
- Likely files: wallet application/infrastructure and integration tests. Complexity High; risk lock ordering and shared transaction semantics.
- Implementation: rewired `PaymentWalletAdapter` balance reads to the Wallet query port and hold/capture/release plus agent cash movements to append through `LedgerPort`. Wallet rows are locked in UUID order; operation IDs retain argument fingerprints; held amounts are checked per payment; capture allocates bill proceeds to a system clearing wallet, retained fees to revenue, and commission to the agent. System wallets are Wallet-owned and provisioned once. The V422 entry type constraint now includes biller settlement.
- Tests: updated adapter tests for Ledger posting/allocation, release posting, top-up approval and decline, rollback, and H2 wallet-lock serialization. Current-source execution and transaction/concurrency verification are pending because Docker container execution stalled before compilation.

### WAL-04 — Implement top-up and agent cash — IN PROGRESS
- Purpose/scope: simulated card authorization boundary and atomic agent debit/customer credit operation; Wallet coordinates Ledger only.
- Dependencies: WAL-01, LED-02, AUD-02; gateway/agent-cash contract approval.
- Expected behavior/tests: approved/declined card, invalid amount, idempotency, insufficient agent funds, both sides commit or roll back.
- Acceptance/deliverable: no balance mutation outside ledger; simulated gateway failure creates no money entry.
- Likely files: wallet application/API adapter and tests. Complexity High; risk duplicated Seif payment logic.
- Implementation: agent cash transfer is already routed by WAL-03 through one balanced Ledger posting with stable wallet lock order and operation ID. Added Wallet-owned `WalletTopUpPort` and `CardAuthorizationPort`; the Payment API now accepts a payment token and required idempotency key, while Wallet's local simulator approves only `SIMULATED_APPROVED`. Declines create no Ledger entry; approved top-ups add one AVAILABLE/TOP_UP entry and are covered by the same Ledger audit transaction. The token is fingerprinted for idempotency and not persisted; approved authorization references are deterministic in the simulator. Closed accounts are rejected before authorization.
- Tests written: simulator approval/decline, Wallet top-up replay and Ledger posting, declined top-up with no posting, transaction rollback on Ledger failure, Payment-to-Wallet delegation, and rejection of reusing a closed account wallet. Current-source execution is pending because Docker container execution stalled before compilation.

### WAL-05 — Verify concurrency and port integration — IN PROGRESS
- Purpose/scope: database-backed concurrent-operation tests and final WalletPort contract conformance.
- Dependencies: WAL-03, WAL-04.
- Expected behavior/tests: racing holds/spends, retries, DB failures, final ledger/balance reconciliation on PostgreSQL 17.
- Acceptance/deliverable: invariants hold under concurrency and relevant H2/Postgres regression suites pass.
- Likely files: wallet integration tests/config only. Complexity High; risk environment-specific isolation/locking.
- Implementation status: WalletPort reads use ledger-derived balances; movement writers acquire wallet row locks in sorted UUID order and join Ledger's REQUIRED database transaction. Added an H2 concurrent-top-up serialization test. Multi-threaded/PostgreSQL 17 execution and full port regression remain pending because the latest container run did not reach compilation.

Wallet module DoD: WAL-01–05 complete; WalletPort and financial invariants verified; review/docs/commits complete; Wallet-only PR to develop; Nada approves merge; integration confirmed.

