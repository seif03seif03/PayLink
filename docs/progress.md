# PayLink Phase 2 Progress

**Owner:** Seif Mohamed (team lead; Payment Processing, Fees and Commissions, Fraud Checks, Notifications)
**Branch:** `feature/seif-phase2`
**Last updated:** 2026-12-15
**Current stage:** T2 Strategy refactor, T3.2, and T4.1–T4.3 complete; next task T5.1 payment idempotency and first-request orchestration.
**Latest implementation commit:** `6b66c2b` — Complete Phase 2 fees, quotes, fraud, and limits
**Verification:** On 2026-12-13, Docker Java 25 `./mvnw -B clean verify` passed with clean Checkstyle and 79 tests after T4.3. The daily-limit persistence suite passed on H2 and PostgreSQL 17, including concurrent reservations constrained to the configured cap. PostgreSQL 17 applied V409 and confirmed both daily-limit tables and ten constraints. Host Maven cache access remains an environment issue; Docker is the verified build path.

## Task board

### T0 — Shared-contract alignment

- [x] **T0.1** Define dependency-free cross-module contracts. **Owner:** Seif. **Depends on:** none. **Done when:** account, wallet, audit, catalog, biller, fee, fraud, payment, and notification boundaries are documented. **Verify:** direct `javac` contract compilation (passed with JDK 21 on 2026-12-09).
- [x] **T0.2** Freeze wallet capture allocation and idempotency semantics. **Owner:** Seif. **Depends on:** T0.1. **Done when:** `CaptureFundsCommand` and idempotency semantics are documented as the integration baseline. **Verify:** direct contract compilation. **Progress:** adapter review is deferred to integration; it does not block Seif's work.
- [x] **T0.3** Freeze catalog, gateway, callback, and reconciliation semantics. **Owner:** Seif. **Depends on:** T0.1. **Done when:** catalog mapping and authoritative provider-outcome rules are documented as the integration baseline. **Verify:** catalog branch comparison and direct contract compilation. **Progress:** Ahmed's adapter review is deferred to integration; it does not block Seif's work.

### T1 — Payment state machine and domain model

- [x] **T1.1** Implement Payment aggregate, status history, and allowed transition map. **Owner:** Seif. **Depends on:** T0.1. **Done when:** only documented transitions are possible and terminal statuses reject changes. **Verify:** valid/invalid-transition unit tests. **Progress:** verified by `./mvnw.cmd -B verify` with JDK 25; lifecycle tests passed.
- [x] **T1.2** Implement payment status queries and immutable history read model. **Owner:** Seif. **Depends on:** T1.1. **Done when:** a payment can be found by internal ID/reference with ordered transition history. **Verify:** repository/service tests. **Progress:** verified by `./mvnw.cmd -B verify`; query tests passed.

### T2 — Fees and commissions

- [x] **T2.1** Persist fee rules, promotions, and limits using migrations coordinated with Ahmed. **Owner:** Seif. **Depends on:** Ahmed JPA/Flyway integration. **Done when:** fixed, percentage, and tiered rules plus effective dates are stored. **Verify:** migration and repository tests. **Progress:** JPA entities/repositories and PostgreSQL migration V405 follow Ahmed's V401–V404. All five migrations applied successfully in order to PostgreSQL 17; repository persistence exercised by fee integration tests.
- [x] **T2.2** Implement fee calculation and promotion selection. **Owner:** Seif. **Depends on:** T2.1. **Done when:** one active biller promotion sets fee to zero and quote totals are exact EGP values. **Verify:** fixed, percentage-minimum, tiered, and promotion tests. **Progress:** `FeeCalculationService` selects effective rules/promotions using one repeatable-read snapshot, calculates fixed/percentage/tiered fees, and returns exact `Money` totals. All related integration tests passed.
- [x] **T2.3** Implement 40% commission calculation and configuration update invalidation. **Owner:** Seif. **Depends on:** T2.2. **Done when:** commission is zero for zero fee and configuration changes affect only future quotes. **Verify:** commission and quote-snapshot tests. **Progress:** 40% commission is implemented in `FeeCalculationService`; `FeeConfigurationService` versions fee rules, promotions, and limits and closes prior windows atomically. Tests confirmed zero commission for zero fees and existing quote values stay unchanged after a fee rule replacement. Admin API/audit integration remains in T7.2.
- [x] **T2.4** Refactor fee algorithms to the Strategy pattern. **Owner:** Seif. **Depends on:** T2.2, T2.3. **Done when:** fixed, percentage, tiered, and promotion fee algorithms are interchangeable strategies while the existing `FeeCalculator` contract, 40% commission, fee selection, rounding, and quote behavior are preserved. **Verify:** `FeeCalculationStrategyTests` plus `FeePricingIntegrationTests`; Docker full clean verify. **Progress:** `FeeCalculationService` selects one Spring-injected strategy; the four implementations are `FixedFeeStrategy`, `PercentageFeeStrategy`, `TieredFeeStrategy`, and `PromotionalFeeStrategy`. RED was observed when the test-first test suite failed to compile due to missing strategy types. GREEN passed 11 focused tests; refactor review and rerun passed the same 11; final clean verify passed 61 tests with clean Checkstyle. See `docs/design-patterns.md`.

### T3 — Inquiry and quotes

- [x] **T3.1** Implement catalog validation, bill inquiry, and fee quote orchestration. **Owner:** Seif. **Depends on:** T2.2. **Done when:** inquiry never moves funds and returns a server-side quote only. **Verify:** eight service tests with catalog/gateway fakes; Docker `./mvnw -B verify` passed with 52 tests and clean Checkstyle. **Progress:** active-service lookup and catalog-owned input validation happen before biller inquiry; response amounts are checked against service limits and the fee calculation; a configurable 5-minute (default) immutable quote snapshot is returned with a canonical SHA-256 input fingerprint. No wallet port is called. Snapshot persistence and single-use consumption remain T3.2.
- [x] **T3.2** Persist immutable, expiring, single-use quote snapshots. **Owner:** Seif. **Depends on:** T3.1. **Done when:** altered account/agent/service/customer inputs, expired quotes, and repeat or concurrent consumption are rejected. **Verify:** `BillInquiryServiceTests` and `QuotePersistenceIntegrationTests`; Docker Java 25 `./mvnw -B clean verify` passed with 57 tests and clean Checkstyle; PostgreSQL 17 applied V406 and confirmed one quote table with five constraints. **Progress:** Added `QuotePort.save` and atomic `consume`, immutable snapshot persistence, expiry/integrity checks, a single-use consumption marker, and migration V406. TDD evidence is recorded below.

### T4 — Fraud and limits

- [x] **T4.1** Persist first-seen payment attempts and implement account-status checks. **Owner:** Seif. **Depends on:** T0.1 contracts. **Done when:** rejected attempts are recorded and account status is read only through `AccountPort`. **Verify:** `PaymentAttemptServiceTests`, `PaymentAttemptPersistenceIntegrationTests`, Docker `./mvnw -B clean verify` (66 tests, clean Checkstyle), and PostgreSQL 17 validation of V407. **Progress:** ACTIVE accounts may proceed to later fraud checks; BLOCKED and CLOSED attempts are recorded with rejection reasons. Persistence is in `payment_attempt`, migration V407 has no FK dependency on Ahmed's tables, and tests use an `AccountPort` stub. Coordinate migration numbering/merge before integration.
- [x] **T4.2** Implement concurrent sliding 60-second velocity blocking. **Owner:** Seif. **Depends on:** T4.1. **Done when:** the sixth first-seen attempt blocks for ten minutes without races. **Verify:** `PaymentAttemptPersistenceIntegrationTests` covers the sixth attempt, just-inside and exact window boundaries, and eight concurrent first submissions; the six persistence tests passed against H2 and PostgreSQL 17. Docker `./mvnw -B clean verify` passed with 70 tests and clean Checkstyle. **Progress:** Added per-account lock rows with pessimistic locking, counted all persisted first-seen attempts in `(now - 60 seconds, now]`, and calls `AccountPort.blockUntil` for ten minutes on attempt six. V408 loosens the persistence check to allow `VELOCITY_LIMIT_EXCEEDED` on an ACTIVE account and creates the lock table.
- [x] **T4.3** Implement configured single-payment and daily limits. **Owner:** Seif. **Depends on:** T2.1, T4.1. **Done when:** verification-tier rules enforce single-payment and daily caps using Africa/Cairo day boundaries, and cap capacity is atomically reserved before later wallet execution. **Verify:** `PaymentLimitServiceTests`, `DailyPaymentLimitPersistenceTests`, `FeePricingIntegrationTests`; Docker `./mvnw -B clean verify` passed with 79 tests and clean Checkstyle; PostgreSQL 17 reservation concurrency tests and V409 migration validation passed. **Progress:** Added a Fees-owned `PaymentLimitRulePort`, Payment-owned limit policy and reservation port, persistence entities/locking, and V409. BASIC/VERIFIED rules are read from the effective configuration; the policy checks account status and single-payment bounds, then reserves bill amount for the Africa/Cairo business day. T5.1/T5.2 must invoke this policy before `WalletPort.hold` and commit/release reservations on the payment outcome.

### T5 — Payment execution and provider resolution

- [ ] **T5.1** Persist payment idempotency records and first-request orchestration. **Owner:** Seif. **Depends on:** T1.1, T3.2, T4.3. **Done when:** exact replay returns original payment; conflicting reuse rejects. **Verify:** duplicate and concurrent request tests.
- [ ] **T5.2** Integrate idempotent hold, capture, and release operations. **Owner:** Seif + Nada. **Depends on:** T5.1. **Done when:** hold equals quote total; completion captures; definitive failure releases exactly once. **Verify:** Wallet-port integration tests.
- [ ] **T5.3** Implement durable submission/re-query jobs and outcome resolution. **Owner:** Seif + Ahmed. **Depends on:** T5.2. **Done when:** timeout becomes Unknown, holds remain, and authoritative evidence resolves through the state machine. **Verify:** timeout, callback, reconciliation, and duplicate-evidence tests.

### T6 — Notifications

- [ ] **T6.1** Persist notification and delivery-attempt records plus templates. **Owner:** Seif. **Depends on:** Ahmed JPA/Flyway merge. **Done when:** SMS and push are independently tracked per terminal payment outcome. **Verify:** migration/repository tests.
- [ ] **T6.2** Implement post-commit asynchronous event listener and delivery adapters. **Owner:** Seif. **Depends on:** T6.1, event infrastructure from Ahmed. **Done when:** notification work cannot roll back a payment. **Verify:** event listener isolation test.
- [ ] **T6.3** Implement deduplication and retry scheduling. **Owner:** Seif. **Depends on:** T6.2. **Done when:** duplicate events deliver once and an initial attempt plus three retries ends as Undelivered. **Verify:** duplicate/retry tests.

### T7 — API, search, and authorization

- [ ] **T7.1** Add inquiry, payment, status, and support-search endpoints. **Owner:** Seif. **Depends on:** T3–T5. **Done when:** clients never submit authoritative amount/fee/total and search respects customer/agent/support scope. **Verify:** MVC/API authorization tests.
- [ ] **T7.2** Add fee/limit administration endpoints and audit integration. **Owner:** Seif + Nada. **Depends on:** T2.3, authentication/roles. **Done when:** only authorized admins alter future configurations and each change is audited. **Verify:** authorization/audit tests.

### T8 — Integration and verification

- [ ] **T8.1** Merge reviewed Ahmed and Nada work into an integration branch. **Owner:** Seif. **Depends on:** T0.2, T0.3. **Done when:** module boundaries and migration numbering are conflict-free. **Verify:** code review and clean merge.
- [ ] **T8.2** Repair Maven wrapper/bootstrap and run full verification. **Owner:** team. **Depends on:** JDK 25 availability and wrapper diagnosis. **Done when:** `./mvnw -B verify` succeeds. **Verify:** CI/local Maven output.
- [ ] **T8.3** Run end-to-end financial correctness scenarios. **Owner:** team. **Depends on:** T5, T6, T8.1. **Done when:** duplicate, concurrent-hold, failure-release, Unknown, and notification-failure scenarios pass. **Verify:** integration test suite.

## Blockers and recorded decisions

## TDD evidence

Strict TDD became mandatory on 2026-12-13. Completed work before that date is not retroactively represented as TDD; where the original notes show passing tests, the test and final result are recorded, while RED/refactor ordering remains explicitly unverified. New work must record all five evidence fields before its task is marked complete.

| Task | Tests written | RED verified | GREEN | REFACTOR | Final verification |
| --- | --- | --- | --- | --- | --- |
| T0.1 | Dependency-free contract compilation | Not recorded — pre-rule | Compile passed; ordering not recorded | Not recorded — pre-rule | Direct `javac` passed (JDK 21, 2026-12-09) |
| T0.2 | Contract compilation | Not recorded — pre-rule | Compile passed; ordering not recorded | Not recorded — pre-rule | Direct contract compilation; adapter review deferred |
| T0.3 | Catalog compatibility review and contract compilation | Not recorded — pre-rule | Review/compile passed; ordering not recorded | Not recorded — pre-rule | Catalog contract baseline verified by inspection |
| T1.1 | Valid/invalid payment transition tests | Not recorded — pre-rule | Lifecycle suite passed; ordering not recorded | Not recorded — pre-rule | Maven verify passed; lifecycle tests passed |
| T1.2 | Payment query and ordered history tests | Not recorded — pre-rule | Query tests passed; ordering not recorded | Not recorded — pre-rule | Maven verify passed; query tests passed |
| T2.1 | Fee persistence and repository integration tests | Not recorded — pre-rule | Persistence tests passed; ordering not recorded | Not recorded — pre-rule | V401–V405 and repository checks passed on PostgreSQL 17 |
| T2.2 | Fixed, percentage, tier, and promotion tests | Not recorded — pre-rule | Fee tests passed; ordering not recorded | Not recorded — pre-rule | Fee integration tests passed |
| T2.3 | Commission and quote-version stability tests | Not recorded — pre-rule | Fee configuration tests passed; ordering not recorded | Not recorded — pre-rule | Fee integration tests passed |
| T2.4 | Four strategy unit tests for fixed, percentage/minimum/rounding, tier threshold, and promotion selection; seven existing integration tests retained | Yes — first test run failed at test compilation because the strategy package/classes were absent | Yes — four unit and seven integration tests passed | Yes — reviewed implementation for unnecessary abstraction and reran focused suites; all 11 passed | Docker clean verify: 61 tests, zero failures/errors, zero Checkstyle violations |
| T3.1 | Eight inquiry service tests | Not recorded — pre-rule | Inquiry tests passed; ordering not recorded | Not recorded — pre-rule | Docker Maven verify passed with 52 tests |
| T3.2 | Five quote persistence integration tests plus inquiry snapshot persistence assertion | Yes — tests first failed at test compilation because the quote contract lacked consume/save types and methods; a follow-up agent-context test likewise failed because the command lacked agent context | Yes — 13 focused tests passed | Yes — removed a redundant assertion and aligned migration fingerprint type; focused suite passed again | Docker clean verify: 57 tests, zero Checkstyle violations; V406 applied on PostgreSQL 17 and table plus five constraints confirmed |
| T4.1 | Three service tests for ACTIVE/BLOCKED/CLOSED outcomes, persistence order, and captured attempt values; two H2/JPA tests for accepted and rejected record persistence | Yes — first test run failed at test compilation because `PaymentAttemptService`, `PaymentAttemptDecision`, `PaymentAttempt`, and `PaymentAttemptRepository` did not exist | Yes — all five focused tests passed after setting a deterministic integration-test clock | Yes — reviewed the service/entity/DDL for scope and kept status ownership behind `AccountPort`; added a shared test-only AccountPort stub for Spring contexts | Docker Java 25 clean verify: 66 tests, zero failures/errors, zero Checkstyle violations; PostgreSQL 17 confirmed V407 table, five constraints, and account/time index |
| T4.2 | Four integration cases for sixth attempt/ten-minute block, just-inside and exact 60-second boundaries, and eight concurrent submissions for a fresh account | Yes — with production velocity logic absent, the sixth and just-inside attempts were approved, and all eight concurrent attempts were approved | Yes — 9 focused H2 tests passed; all 6 persistence tests passed against PostgreSQL 17 | Yes — replaced dialect-specific H2 SQL with database-selected atomic upserts (PostgreSQL `ON CONFLICT`, H2 `MERGE`); reran H2 and PostgreSQL suites and full verification | Docker Java 25 clean verify: 70 tests, zero failures/errors, zero Checkstyle violations; V407–V408 applied on PostgreSQL 17 and active-account velocity rejection passed the constraint |
| T4.3 | 5 `PaymentLimitServiceTests`, 3 `DailyPaymentLimitPersistenceTests`, and 1 effective-limit configuration test | Yes — focused tests first failed compilation due to missing limit contracts, service, and reservation persistence types | Yes — 16 focused tests passed; reservation integration also passed on PostgreSQL 17 | Yes — separated Fees rule lookup from Payment reservation ownership, used a database account lock for concurrency, and reran focused and full suites | Docker Java 25 clean verify: 79 tests, zero failures/errors, zero Checkstyle violations; PostgreSQL 17 concurrency test and V409 schema validation passed |
| T5.1 | Not started | Not started | Not started | Not started | Not run |
| T5.2 | Not started | Not started | Not started | Not started | Not run |
| T5.3 | Not started | Not started | Not started | Not started | Not run |
| T6.1 | Not started | Not started | Not started | Not started | Not run |
| T6.2 | Not started | Not started | Not started | Not started | Not run |
| T6.3 | Not started | Not started | Not started | Not started | Not run |
| T7.1 | Not started | Not started | Not started | Not started | Not run |
| T7.2 | Not started | Not started | Not started | Not started | Not run |
| T8.1 | Not started | Not started | Not started | Not started | Not run |
| T8.2 | Not started | Not started | Not started | Not started | Not run |
| T8.3 | Not started | Not started | Not started | Not started | Not run |

| ID | Status | Decision or blocker | Owner / next action |
| --- | --- | --- | --- |
| B1 | Monitor | Ahmed's catalog branch owns migrations V401–V404. Seif's V405 fee migration references Ahmed's catalog tables and must be integrated after them. V407–V409 fraud/limit schemas are standalone; migration numbering still needs review when branches are combined. | Ahmed/Seif: integrate branches and run migrations in order. |
| B2 | Monitor | Nada will implement Wallet, Account, and Audit adapters behind the frozen shared ports, including account reads and ledger allocation for capture and commission. T4.1 uses the AccountPort contract and a test adapter; production adapter integration remains pending. | Nada: integrate AccountPort before runtime fraud flow; Wallet before T5.2. |
| B3 | Resolved | Maven wrapper's non-symlink cache-directory check was repaired and full Maven verification passed with JDK 25. | No further action. |
| B4 | Resolved by Docker | Host Maven cannot access the user-level cache lock. The Java 25 Docker run completed `mvn verify` successfully; Docker also applied migrations V401–V405 to PostgreSQL 17. | Continue using the Docker build/test path; host cache repair is optional. |
| D1 | Locked | Exact idempotency replay returns the original result and is not a new fraud attempt; conflicting key reuse is rejected and counted. | Payment/Fraud implementation. |
| D2 | Locked | Provider timeout is Unknown; only authenticated callbacks, status queries, or reconciliation can resolve it. | Payment/Biller integration. |
| D3 | Locked | Notification policy is one initial attempt plus three retries, then Undelivered. | Notifications implementation. |
