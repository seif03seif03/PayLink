# PayLink – Architecture Decision Records

## Purpose

This document records why PayLink's architecture and technical constraints were selected, with links to the requirements and implementation evidence. It is deliberately separate from the implementation catalogue in [design-patterns.md](design-patterns.md) and the task tracker in [progress.md](progress.md).

## How to use this document

ADRs are numbered sequentially and each records one concern. A status describes the decision, not whether every planned feature has shipped. An Accepted ADR may therefore describe an agreed architectural direction whose implementation is partial; its evidence section says what exists today.

- **Proposed:** Under consideration; not approved.
- **Accepted:** Approved by a documented project decision, requirements sign-off, or explicit team agreement.
- **Superseded:** Replaced by a newer ADR.
- **Deprecated:** No longer recommended or applicable.

When adding an ADR, use the next number, record the real decision date or `Unknown`, link evidence, and state when rationale or alternatives were not documented. Do not infer approvals, discussions, or implementation from diagrams alone.

## Table of contents

1. [ADR-001: Layered modular monolith](#adr-001-layered-modular-monolith)
2. [ADR-002: Java 25, Spring Boot, and Maven](#adr-002-java-25-spring-boot-and-maven)
3. [ADR-003: Module communication through immutable ports and contracts](#adr-003-module-communication-through-immutable-ports-and-contracts)
4. [ADR-004: PostgreSQL with versioned Flyway migrations](#adr-004-postgresql-with-versioned-flyway-migrations)
5. [ADR-005: Spring Data JPA repositories and explicit transaction boundaries](#adr-005-spring-data-jpa-repositories-and-explicit-transaction-boundaries)
6. [ADR-006: Exact EGP money representation](#adr-006-exact-egp-money-representation)
7. [ADR-007: Persisted, effective-dated fee and limit configuration](#adr-007-persisted-effective-dated-fee-and-limit-configuration)
8. [ADR-008: Immutable server-side quote snapshots](#adr-008-immutable-server-side-quote-snapshots)
9. [ADR-009: Explicit payment lifecycle state machine](#adr-009-explicit-payment-lifecycle-state-machine)
10. [ADR-010: Strategy pattern for fee calculation](#adr-010-strategy-pattern-for-fee-calculation)
11. [ADR-011: Biller integration behind a common gateway port](#adr-011-biller-integration-behind-a-common-gateway-port)
12. [ADR-012: REST API and versioning approach](#adr-012-rest-api-and-versioning-approach)
13. [ADR-013: Authentication and authorization approach](#adr-013-authentication-and-authorization-approach)
14. [ADR-014: Docker development stack and GitHub Actions verification](#adr-014-docker-development-stack-and-github-actions-verification)
15. [ADR-015: Test layers and database isolation](#adr-015-test-layers-and-database-isolation)
16. [ADR-016: Test-driven development as a continuing project rule](#adr-016-test-driven-development-as-a-continuing-project-rule)
17. [ADR-017: Event-driven evolution for notifications and reconciliation](#adr-017-event-driven-evolution-for-notifications-and-reconciliation)

---

### ADR-001: Layered modular monolith

**Status:** Accepted

**Date:** Unknown

**Context:** The brief requires a layered or hexagonal modular monolith for the initial architecture and Phase 2 foundation. PayLink needs clear business ownership boundaries while remaining deployable as one backend.

**Decision:** Organize the backend as a modular monolith, with application, domain, infrastructure, and dependency-free shared contract packages. Keep module implementation details behind ports and avoid cross-module persistence access.

**Alternatives Considered:** The brief permits layered or hexagonal organization. A distributed service architecture is a later evolution option in the brief; no recorded comparison or decision to begin with microservices was found.

**Consequences:** One deployable application keeps local development and transactional workflows straightforward. Package boundaries require discipline because modules share a runtime and can otherwise become coupled. The original detailed rationale beyond the brief is not recorded.

**Implementation Evidence:** [Project brief](../tmp/pdfs/brief.txt) section 3.4; [requirements](requirements.md); [application entry point](../src/main/java/com/paylink/PaylinkApplication.java); package areas under `src/main/java/com/paylink/`.

**Related Decisions:** ADR-002, ADR-003, ADR-017.

---

### ADR-002: Java 25, Spring Boot, and Maven

**Status:** Accepted

**Date:** 2026-11-26 (requirements sign-off)

**Context:** The brief asked the team to select a language and framework during Phase 1 and keep that choice fixed for Phase 2.

**Decision:** Use Java 25, Spring Boot, and Maven with the Maven Wrapper. The requirements pack records this as the team decision and the signed framework choice.

**Alternatives Considered:** The brief listed .NET, Node/NestJS, and Python/FastAPI as alternatives. The project did not record a detailed comparative evaluation.

**Consequences:** The team shares one JVM build and Spring dependency-injection, web, validation, and persistence stack. Developers and CI require Java 25 or the documented Docker build path. Framework rationale beyond choosing and freezing the team stack is not documented.

**Implementation Evidence:** [requirements decision](requirements.md) sections 8.2–10; [Maven configuration](../pom.xml); [Maven Wrapper](../mvnw); [Dockerfile](../Dockerfile); [CI workflow](../.github/workflows/ci.yml).

**Related Decisions:** ADR-001, ADR-014, ADR-015.

---

### ADR-003: Module communication through immutable ports and contracts

**Status:** Accepted for Seif's shared-contract baseline; teammate adapter alignment remains pending

**Date:** 2026-12-09

**Context:** Payment Processing integrates with Wallet, Account, Audit, Catalog, Biller, Fees, Fraud, and Notifications, which have different owners. Direct entity or repository access would couple independently developed modules.

**Decision:** Use dependency-free interfaces and immutable request/result types in `com.paylink.contracts` at module boundaries. A module calls another through its port and does not access that module's persistence. Contracts state financial allocation, idempotency, quote, and provider-resolution semantics.

**Alternatives Considered:** Direct cross-module service/repository calls would violate the documented boundary. No other alternative comparison was recorded.

**Consequences:** Teams can implement adapters independently and avoid sharing JPA entities. Contracts need coordinated changes, and the contract-review packet records that adapter confirmation from Ahmed and Nada is still required before integration is complete.

**Implementation Evidence:** [Phase 2 contracts](phase2-contracts.md); interfaces under [contracts](../src/main/java/com/paylink/contracts/); [contract review packet](contract-review.md); current progress tasks T0 and T8.1.

**Related Decisions:** ADR-001, ADR-011, ADR-017.

---

### ADR-004: PostgreSQL with versioned Flyway migrations

**Status:** Accepted

**Date:** 2026-11-26 (requirements sign-off)

**Context:** The brief requires a relational database and schema migrations stored in the repository. PayLink stores payment, wallet, fee, and quote data where durable constraints matter.

**Decision:** Use PostgreSQL 17 and Flyway versioned SQL migrations. Configure Hibernate schema handling to `validate`, so the ORM checks the migrated schema rather than creating or updating production tables.

**Alternatives Considered:** A relational database is required by the brief; the framework decision record specifically selects PostgreSQL 17. No NoSQL alternative analysis was recorded.

**Consequences:** The database enforces constraints, decimal precision, unique keys and effective windows. This checkout includes the catalog prerequisites V401–V404 for fee migration V405. The [combined migration sequence](phase2-contracts.md#database-migrations) keeps the existing V407 and V410 table layouts intact and adds the incoming owner-based payment records at V416.

**Implementation Evidence:** [requirements sign-off](requirements.md); [application database configuration](../src/main/resources/application.properties); [V405 fee migration](../src/main/resources/db/migration/V405__fee_promotion_and_limit_rules.sql); [V406 quote migration](../src/main/resources/db/migration/V406__quote_snapshots.sql); [progress integration blocker](progress.md).

**Related Decisions:** ADR-005, ADR-006, ADR-007, ADR-008.

---

### ADR-005: Spring Data JPA repositories and explicit transaction boundaries

**Status:** Accepted for implemented persistence areas

**Date:** 2026-12-12 (first recorded fee persistence implementation)

**Context:** Fee configuration and quote snapshots need durable access, and configuration updates or quote use must be protected from partial writes and races.

**Decision:** Use Spring Data JPA repositories behind module-owned persistence code. Apply transactions at application/persistence operations: fee calculation reads rule and promotion in a repeatable-read transaction; fee version replacements update the old and new records transactionally; quote consumption locks the quote row and marks it consumed atomically.

**Alternatives Considered:** No repository technology or isolation comparison was recorded. Repository interfaces and transactions are implementation-backed choices; the original selection rationale is not documented.

**Consequences:** Persistence logic is testable through repositories and database constraints. Transaction isolation and pessimistic locking give clear consistency boundaries, with database-specific behavior to validate on PostgreSQL as well as the H2 test database.

**Implementation Evidence:** [fee repositories](../src/main/java/com/paylink/fees/infrastructure/); [fee calculation transaction](../src/main/java/com/paylink/fees/application/FeeCalculationService.java); [configuration service](../src/main/java/com/paylink/fees/application/FeeConfigurationService.java); [quote repository](../src/main/java/com/paylink/payment/infrastructure/QuoteSnapshotRepository.java); [quote adapter](../src/main/java/com/paylink/payment/infrastructure/QuotePersistenceAdapter.java).

**Related Decisions:** ADR-004, ADR-007, ADR-008, ADR-015.

---

### ADR-006: Exact EGP money representation

**Status:** Accepted

**Date:** Unknown

**Context:** Billing and wallet operations move real-value amounts. Floating-point arithmetic can introduce representation errors, and the brief requires exact decimal money.

**Decision:** Represent EGP amounts with `BigDecimal` in the `Money` value type. API or stored values permit no more than two fractional digits; calculation boundaries use `HALF_UP` once through `Money.rounded`. Do not use `float` or `double` for money.

**Alternatives Considered:** Binary floating-point is ruled out by the brief. Integer piasters were not selected as the shared internal representation; the requirements say a biller-specific piaster format should be converted inside its adapter.

**Consequences:** Money values remain exact at module boundaries and database columns can use fixed decimal precision. Callers must distinguish validation (`Money.of`) from calculation rounding (`Money.rounded`).

**Implementation Evidence:** [Money.java](../src/main/java/com/paylink/contracts/common/Money.java); [Money tests](../src/test/java/com/paylink/contracts/common/MoneyTests.java); [financial semantics](phase2-contracts.md); EGP precision decision D-17 in [requirements](requirements.md).

**Related Decisions:** ADR-007, ADR-008, ADR-011.

---

### ADR-007: Persisted, effective-dated fee and limit configuration

**Status:** Accepted

**Date:** Unknown

**Context:** Fees and limits must be editable at runtime, promotions have date windows, and a configuration update must not silently rewrite values already quoted to a customer.

**Decision:** Store fee rules, biller promotions, and payment limits in PostgreSQL with half-open effective intervals. Version changes by closing the prior interval and inserting a new row transactionally. A promotion applies to its biller and makes the fee zero. Agent commission is a separate calculation equal to 40% of the actual fee; zero fee means zero commission.

**Alternatives Considered:** Requirements decision D-05 selects database configuration rather than file-only configuration. The earlier requirements mention cache refresh, while the Phase 2 implementation reads the database for each quote; the reason for not using a cache is not documented. No other alternatives were recorded.

**Consequences:** Runtime updates take effect at defined instants and quotes can retain their fee. Configuration writes need an effective time and coordinated migration numbering. Promotion and commission policy are explicit and tested.

**Implementation Evidence:** [fee entities](../src/main/java/com/paylink/fees/domain/); [fee calculation](../src/main/java/com/paylink/fees/application/FeeCalculationService.java); [configuration versioning](../src/main/java/com/paylink/fees/application/FeeConfigurationService.java); [V405](../src/main/resources/db/migration/V405__fee_promotion_and_limit_rules.sql); [fee integration tests](../src/test/java/com/paylink/fees/application/FeePricingIntegrationTests.java); D-05 and D-08 in [requirements](requirements.md).

**Related Decisions:** ADR-006, ADR-008, ADR-010.

---

### ADR-008: Immutable server-side quote snapshots

**Status:** Accepted in requirements and current quote implementation

**Date:** 2026-12-13 (persistence and consumption implementation recorded; original D-12 date unknown)

**Context:** Fee configuration can change after inquiry, and clients must not be able to alter a biller, input, amount, fee, or total between inquiry and payment. A quote must also be used at most once and only before expiry.

**Decision:** Create an immutable server-side quote containing service/account/agent context, a canonical customer-input fingerprint, bill and fee amounts, total, fee-rule reference, and timestamps. Persist it. At payment initiation, atomically verify ownership/context/fingerprint/expiry and mark it consumed for one payment. The default quote TTL is configurable at five minutes.

**Alternatives Considered:** Client-supplied authoritative prices are rejected by the requirements. No other alternatives were recorded.

**Consequences:** Existing quotes remain stable when fee rules change; the payment flow can trust stored values. Quotes require cleanup/retention policy as the table grows; no cleanup policy is implemented or documented. A database row lock serializes concurrent consumption.

**Implementation Evidence:** [QuoteSnapshot](../src/main/java/com/paylink/contracts/payment/QuoteSnapshot.java); [QuotePort](../src/main/java/com/paylink/contracts/payment/QuotePort.java); [quote persistence](../src/main/java/com/paylink/payment/infrastructure/); [V406](../src/main/resources/db/migration/V406__quote_snapshots.sql); [BillInquiryService](../src/main/java/com/paylink/payment/application/BillInquiryService.java); [quote persistence tests](../src/test/java/com/paylink/payment/application/QuotePersistenceIntegrationTests.java); D-12 in [requirements](requirements.md).

**Related Decisions:** ADR-006, ADR-007, ADR-009.

---

### ADR-009: Explicit payment lifecycle state machine

**Status:** Accepted

**Date:** 2026-12-09 (implementation history); original lifecycle decision date unknown

**Context:** A bill payment can fail at several points, and a timeout does not prove that the biller did not receive a request. The payment lifecycle must prevent illegal status changes and unsafe fund release.

**Decision:** Define allowed payment transitions centrally. `UNKNOWN` may resolve only to `COMPLETED` or `FAILED`; `FAILED` may transition to `REFUNDED`; `COMPLETED`, `REJECTED`, and `REFUNDED` are terminal. The design and contracts retain funds while outcome is unknown and require authoritative provider/reconciliation evidence to resolve it.

**Alternatives Considered:** No transition implementation alternative was documented. The brief calls for the lifecycle and State pattern; current code implements a transition-map state machine, not separate GoF state objects. The choice of map representation is implementation evidence; its original rationale is not documented.

**Consequences:** Invalid transitions are rejected. [PaymentExecutionStore](../src/main/java/com/paylink/payment/infrastructure/PaymentExecutionStore.java) reconstructs held and submitted payments from ordered transitions. For a rejection before submission, the original idempotency result supplies the transition, reason and timestamp. Wallet and biller integration still use test adapters.

**Implementation Evidence:** [PaymentStateMachine](../src/main/java/com/paylink/payment/domain/PaymentStateMachine.java); [Payment aggregate](../src/main/java/com/paylink/payment/domain/Payment.java); [transition tests](../src/test/java/com/paylink/payment/domain/PaymentStateMachineTests.java); [payment state diagram](design/payment-state-diagram.mmd); [contract outcome semantics](phase2-contracts.md).

**Related Decisions:** ADR-003, ADR-008, ADR-017.

---

### ADR-010: Strategy pattern for fee calculation

**Status:** Accepted

**Date:** 2026-12-13

**Context:** Fixed, percentage-with-minimum, tiered, and promotional fees use different algorithms. Keeping algorithms in a growing conditional in the fee service makes each algorithm change the orchestration code.

**Decision:** Inject implementations of `FeeCalculationStrategy` into `FeeCalculationService`. The service selects exactly one strategy for the persisted rule and promotion state; strategies calculate fixed, percentage, tiered, or promotional fees. Commission remains separate from fee selection.

**Alternatives Considered:** The previous implementation used a `switch` in `FeeCalculationService`; the project prompt requested a genuine Strategy refactor. No other alternatives were documented.

**Consequences:** Each algorithm can be tested independently and adding an algorithm does not require adding a fee calculation branch to the service. New strategies must have non-overlapping support conditions; the service rejects zero or multiple matches.

**Implementation Evidence:** [design pattern record and verification](design-patterns.md); [strategy interface and implementations](../src/main/java/com/paylink/fees/application/strategy/); [fee orchestration](../src/main/java/com/paylink/fees/application/FeeCalculationService.java); [strategy unit tests](../src/test/java/com/paylink/fees/application/FeeCalculationStrategyTests.java); [fee integration tests](../src/test/java/com/paylink/fees/application/FeePricingIntegrationTests.java).

**Related Decisions:** ADR-006, ADR-007.

---

### ADR-011: Biller integration behind a common gateway port

**Status:** Accepted as a required design boundary; concrete adapters and factory are not implemented in this checkout

**Date:** Unknown

**Context:** The brief includes billers with different protocols and requires adding a new biller without changing payment orchestration. Provider timeouts and responses must be translated into a common payment vocabulary.

**Decision:** Payment Processing depends on `BillerGatewayPort` and common inquiry/submission/outcome contracts. Biller-specific adapters should own protocol translation, timeouts, callbacks, and provider error mapping. A factory or equivalent selection mechanism is required by the documented design flow, but no production factory/adapters are present in this checkout.

**Alternatives Considered:** Calling provider SDKs directly from Payment Processing would couple the payment flow to provider protocols. This is contrary to the documented module boundary. No further alternatives were documented.

**Consequences:** The port gives the payment module a stable integration seam. The architecture is only partially implemented until concrete biller adapters and selection are integrated. Callback authentication must occur before creating a trusted `PaymentResolution`.

**Implementation Evidence:** [BillerGatewayPort](../src/main/java/com/paylink/contracts/biller/BillerGatewayPort.java); [provider DTOs](../src/main/java/com/paylink/contracts/biller/); [contract ownership](phase2-contracts.md); [contract review packet](contract-review.md); [requirements US-15](requirements.md).

**Related Decisions:** ADR-003, ADR-012, ADR-017.

---

### ADR-012: REST API and versioning approach

**Status:** Proposed

**Date:** Unknown

**Context:** The brief requires a REST API with at least 20 endpoints documented with OpenAPI. The current checkout has Spring WebMVC dependencies but contains no application REST controllers or OpenAPI configuration.

**Decision:** No API versioning scheme or controller/service contract has been confirmed by implementation or a recorded approval. Treat REST endpoint structure and versioning as open design work; keep authoritative amounts and fees server-side as the requirements specify.

**Alternatives Considered:** Not documented. URI versioning, header versioning, and unversioned endpoints have not been compared in repository decision records.

**Consequences:** No claims about endpoint routes, response error formats, or API versions can be relied upon yet. T7.1 in the progress tracker remains open.

**Implementation Evidence:** [WebMVC dependency](../pom.xml); [requirements API expectations](../tmp/pdfs/brief.txt) section 3.4; [progress T7.1](progress.md). A source scan found no production controller classes.

**Related Decisions:** ADR-003, ADR-011, ADR-013.

---

### ADR-013: Authentication and authorization approach

**Status:** Proposed

**Date:** Unknown

**Context:** PayLink needs customer, agent, support, and admin access boundaries. The requirements pack explicitly says the authentication method was unspecified and records JWT plus roles as an assumption, not a confirmed stakeholder decision.

**Decision:** No production authentication, password handling, role enforcement, or security filter configuration is present in this checkout. JWT with `CUSTOMER`, `AGENT`, `SUPPORT`, and `ADMIN` roles is a documented proposal only and must not be treated as accepted until confirmed.

**Alternatives Considered:** Not documented. Password hashing algorithm, token issuer/key management, session strategy, and role enforcement alternatives have not been decided in this repository.

**Consequences:** Authenticated endpoint behavior cannot be claimed or safely relied upon yet. Security configuration and authorization tests remain future integration work.

**Implementation Evidence:** D-16 in [requirements](requirements.md) labels JWT and roles as unspecified assumptions; [progress](progress.md) lists T7.1 as open. No Spring Security dependency or production security configuration was found in [pom.xml](../pom.xml) or `src/main`.

**Related Decisions:** ADR-012.

---

### ADR-014: Docker development stack and GitHub Actions verification

**Status:** Accepted

**Date:** 2026-11-24 (CI correction recorded in requirements prompt log)

**Context:** Teammates need a repeatable local application/database environment and CI must build, lint, test, and verify changes on pushes and pull requests.

**Decision:** Use a multi-stage Java 25 Dockerfile, Docker Compose for PostgreSQL and the application, and GitHub Actions to run Maven Wrapper verification and build a Docker image. The workflow does not publish or deploy the image.

**Alternatives Considered:** The initial CI prompt omitted Java version, wrapper usage, pull-request triggers, dependency caching, and Docker build; the requirements correction log records those omissions and the chosen workflow. No broader CI provider comparison is documented.

**Consequences:** Developers can use Docker without a host Maven cache. Maven verification measures line coverage with JaCoCo and enforces a 70% minimum across domain and application logic. CI reports coverage in the job summary. Compose contains the database and application with development credentials. Mock biller containers, deployment and production secret management remain open.

**Implementation Evidence:** [Dockerfile](../Dockerfile); [Docker Compose](../docker-compose.yml); [GitHub Actions workflow](../.github/workflows/ci.yml); [README](../README.md); CI correction note in [requirements](requirements.md).

**Related Decisions:** ADR-002, ADR-004, ADR-015.

---

### ADR-015: Test layers and database isolation

**Status:** Accepted for the current test setup

**Date:** 2026-11-24 (test setup correction recorded in requirements prompt log)

**Context:** The project needs fast domain tests and persistence/application integration tests, while tests should not depend on a developer's local PostgreSQL state.

**Decision:** Use JUnit-based domain/unit tests and Spring Boot integration tests. Persistence tests use an in-memory H2 database with schema create/drop and Flyway disabled; test-only port fakes allow the Spring application context to load before teammate adapters are integrated. Full production migrations and PostgreSQL-specific DDL require separate PostgreSQL verification.

**Alternatives Considered:** A prior test prompt incorrectly treated `@SpringBootTest` as a unit test; the requirements correction log explicitly classifies it as an integration test and adds a lightweight application annotation test. A production-like Testcontainers strategy is not configured in this checkout.

**Consequences:** Tests are isolated and do not require local PostgreSQL for ordinary Maven verification. H2 does not prove PostgreSQL-specific exclusion constraints, Flyway ordering, or all locking semantics; migration checks must be done against PostgreSQL. `PaylinkTestPorts` are test-only and intentionally throw if called without setup.

**Implementation Evidence:** [H2 test configuration](../src/test/resources/application.properties); [test port fakes](../src/test/java/com/paylink/PaylinkTestPorts.java); [fee integration tests](../src/test/java/com/paylink/fees/application/FeePricingIntegrationTests.java); [quote integration tests](../src/test/java/com/paylink/payment/application/QuotePersistenceIntegrationTests.java); [application annotation test](../src/test/java/com/paylink/PaylinkApplicationAnnotationTests.java); [CI workflow](../.github/workflows/ci.yml).

**Related Decisions:** ADR-004, ADR-014, ADR-016.

---

### ADR-016: Test-driven development as a continuing project rule

**Status:** Accepted for remaining Phase 2 development

**Date:** 2026-12-13

**Context:** The project brief requires TDD evidence for Phase 2 features, and the team asked that future development not assume prior code followed TDD.

**Decision:** For remaining Phase 2 work, write behavior tests first, run them and observe the expected failure, implement the minimum needed to pass, refactor, and rerun tests. Record tests, RED, GREEN, REFACTOR, and final verification in `docs/progress.md`. Do not retroactively claim TDD for earlier work without evidence.

**Alternatives Considered:** No alternative was recorded; this is an explicit project instruction.

**Consequences:** Changes have demonstrable behavioral evidence and task status reflects actual verification. It takes additional cycles to write and run focused tests before implementation. The pre-rule tasks are identified as having unrecorded RED/refactor evidence in the tracker.

**Implementation Evidence:** [Project brief TDD requirement](../tmp/pdfs/brief.txt) section 4; [progress TDD evidence table](progress.md); user instruction recorded on 2026-12-13. T3.2 and T2.4 contain recorded RED/GREEN/refactor runs.

**Related Decisions:** ADR-015.

---

### ADR-017: Event-driven evolution for notifications and reconciliation

**Status:** In-process notification delivery implemented. Reconciliation and broker integration remain open.

**Date:** Unknown

**Context:** The brief requires an asynchronous flow and says Notifications and Reconciliation should evolve toward event-driven or service-based operation. The requirements pack still lists broker choice as an open instructor question.

**Decision:** Publish a stable `PaymentOutcomeEvent` within the settlement transaction and store a recovery deadline on the payment. Spring invokes the notification listener after commit. A separate executor creates durable work for each channel, acknowledges creation through the Payment port and schedules retries independently of settlement.

**Alternatives Considered:** In-process delivery keeps the current deployment simple. A transactional outbox and broker would support replay after a process failure but require a relay, retention rules and operational monitoring.

**Consequences:** Rolled-back payments produce no notification. Committed work is deduplicated per event and channel. If the process stops before the listener acknowledges persistence, the worker [recovers the outcome](../src/main/java/com/paylink/payment/infrastructure/PaymentNotificationRecovery.java) from payment history. External delivery providers must still deduplicate on notification ID because a send can succeed before its database transaction commits.

**Implementation Evidence:** [Payment execution](../src/main/java/com/paylink/payment/application/PaymentExecutionService.java), [notification listener](../src/main/java/com/paylink/notification/application/NotificationListener.java), [notification persistence](../src/main/java/com/paylink/notification/infrastructure/NotificationPersistenceAdapter.java) and [delivery tests](../src/test/java/com/paylink/notification/application/).

**Related Decisions:** ADR-001, ADR-003, ADR-009, ADR-011.
