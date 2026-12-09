# PayLink Phase 2 Progress

**Owner:** Seif Mohamed (team lead; Payment Processing, Fees and Commissions, Fraud Checks, Notifications)  
**Branch:** `feature/seif-phase2`  
**Last updated:** 2026-12-09  
**Current stage:** T1.1 Payment State Machine in progress.
**Latest commit:** Pending — T1.1 Payment State Machine implementation
**Verification:** Contract sources compile with the available JDK 21. Maven wrapper bootstrap is currently failing before project compilation.

## Task board

### T0 — Shared-contract alignment

- [x] **T0.1** Define dependency-free cross-module contracts. **Owner:** Seif. **Depends on:** none. **Done when:** account, wallet, audit, catalog, biller, fee, fraud, payment, and notification boundaries are documented. **Verify:** direct `javac` contract compilation (passed with JDK 21 on 2026-12-09).
- [x] **T0.2** Freeze wallet capture allocation and idempotency semantics. **Owner:** Seif. **Depends on:** T0.1. **Done when:** `CaptureFundsCommand` and idempotency semantics are documented as the integration baseline. **Verify:** direct contract compilation. **Progress:** adapter review is deferred to integration; it does not block Seif's work.
- [x] **T0.3** Freeze catalog, gateway, callback, and reconciliation semantics. **Owner:** Seif. **Depends on:** T0.1. **Done when:** catalog mapping and authoritative provider-outcome rules are documented as the integration baseline. **Verify:** catalog branch comparison and direct contract compilation. **Progress:** Ahmed's adapter review is deferred to integration; it does not block Seif's work.

### T1 — Payment state machine and domain model

- [ ] **T1.1** Implement Payment aggregate, status history, and allowed transition map. **Owner:** Seif. **Depends on:** T0.1. **Done when:** only documented transitions are possible and terminal statuses reject changes. **Verify:** valid/invalid-transition unit tests. **Progress:** production sources compile directly with JDK 21; JUnit verification awaits Maven wrapper repair.
- [ ] **T1.2** Implement payment status queries and immutable history read model. **Owner:** Seif. **Depends on:** T1.1. **Done when:** a payment can be found by internal ID/reference with ordered transition history. **Verify:** repository/service tests.

### T2 — Fees and commissions

- [ ] **T2.1** Persist fee rules, promotions, and limits using migrations coordinated with Ahmed. **Owner:** Seif. **Depends on:** Ahmed JPA/Flyway merge. **Done when:** fixed, percentage, and tiered rules plus effective dates are stored. **Verify:** migration and repository tests.
- [ ] **T2.2** Implement fee calculation and promotion selection. **Owner:** Seif. **Depends on:** T2.1. **Done when:** one active biller promotion sets fee to zero and quote totals are exact EGP values. **Verify:** fixed, percentage-minimum, tiered, and promotion tests.
- [ ] **T2.3** Implement 40% commission calculation and configuration update invalidation. **Owner:** Seif. **Depends on:** T2.2. **Done when:** commission is zero for zero fee and configuration changes affect only future quotes. **Verify:** commission and quote-snapshot tests.

### T3 — Inquiry and quotes

- [ ] **T3.1** Implement catalog validation, bill inquiry, and fee quote orchestration. **Owner:** Seif. **Depends on:** T2.2. **Done when:** inquiry never moves funds and returns a server-side quote only. **Verify:** service tests with catalog/gateway fakes.
- [ ] **T3.2** Persist immutable, expiring, single-use quote snapshots. **Owner:** Seif. **Depends on:** T3.1. **Done when:** altered inputs, expired quotes, and repeat consumption are rejected. **Verify:** quote integrity/expiry tests.

### T4 — Fraud and limits

- [ ] **T4.1** Persist first-seen payment attempts and implement account-status checks. **Owner:** Seif. **Depends on:** Ahmed JPA/Flyway merge. **Done when:** rejected attempts are recorded and account status is read only through `AccountPort`. **Verify:** persistence and blocked-account tests.
- [ ] **T4.2** Implement concurrent sliding 60-second velocity blocking. **Owner:** Seif. **Depends on:** T4.1. **Done when:** the sixth first-seen attempt blocks for ten minutes without races. **Verify:** boundary, clock, and concurrency tests.
- [ ] **T4.3** Implement configured single-payment and daily limits. **Owner:** Seif. **Depends on:** T2.1, T4.1. **Done when:** limits reject before wallet hold and use Africa/Cairo business-day boundaries. **Verify:** limit-boundary tests.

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

| ID | Status | Decision or blocker | Owner / next action |
| --- | --- | --- | --- |
| B1 | Monitor | Ahmed's catalog branch owns JPA, PostgreSQL, Flyway, and `V401__catalog_tables.sql`; Seif proceeds with dependency-free domain work and will integrate before persistence. | Ahmed/Seif: merge before migrations. |
| B2 | Monitor | Nada will implement Wallet, Account, and Audit adapters behind the frozen shared ports, including ledger allocation for capture and commission. | Nada: integrate before T5.2. |
| B3 | Open | Maven wrapper bootstrap fails before compilation in this environment; direct JDK compilation is the current contract check only. | Team: diagnose wrapper/JDK 25 setup in T8.2. |
| D1 | Locked | Exact idempotency replay returns the original result and is not a new fraud attempt; conflicting key reuse is rejected and counted. | Payment/Fraud implementation. |
| D2 | Locked | Provider timeout is Unknown; only authenticated callbacks, status queries, or reconciliation can resolve it. | Payment/Biller integration. |
| D3 | Locked | Notification policy is one initial attempt plus three retries, then Undelivered. | Notifications implementation. |
