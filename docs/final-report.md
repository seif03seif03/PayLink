# PayLink final report

**Project status:** the system, tests and local deployment were verified on
18 December 2026. The demo video remains to be recorded.

## 1. Purpose and architecture

PayLink is a Java 25 / Spring Boot backend for paying mock electricity, water
and mobile top-up bills from a wallet. It provides customer accounts, a biller
catalog, fee and commission rules, payment processing, biller integration,
notifications, reconciliation, an audit trail and ledger-backed wallet operations.
PostgreSQL stores the state; Flyway applies versioned schema changes. The REST API
is documented by OpenAPI and served at `/v3/api-docs`, with Swagger UI.

The selected style is a modular monolith with domain, application and infrastructure
packages. Payment calls other modules through typed ports for synchronous work.
A PostgreSQL-backed event bus records terminal payment outcomes in the settlement
transaction and gives Notifications and Reconciliation independently acknowledged
deliveries. Notifications create durable channel work; Reconciliation builds a
settlement worklist. Delivery is at least once. The application and database are
still single-process and single-database failure domains in the local stack.
Generic account notifications and settlement-file scheduling remain in-process.
See [architecture decisions](adr/) and [quality analysis](architecture-analysis.md).

The payment path is: register an account and provision a wallet; top up via a
simulated card; select a biller and service; obtain a server-side inquiry and fee
quote; submit it with an idempotency key; hold funds; call the biller; then capture
the hold on confirmed success or release it on confirmed failure. A timeout is
UNKNOWN and retains the hold until definitive evidence. Mock providers and the
OpenAPI endpoints are started by Compose. The ElectroCo v2 adapter isolates field
name changes, piaster conversion and signed requests; its exact change scope is
documented in [the change report](electroco-v2-change.md).

## 2. Pattern catalogue

| Pattern | Role in PayLink | Main code |
| --- | --- | --- |
| Strategy | Select fixed, percentage, tiered or promotional fee calculation. | `fees/application/strategy/` |
| Adapter | Translate provider-specific biller protocols and shared payment contracts. | `biller/integration/` |
| Factory-style registry | Select a registered provider by normalized biller code and reject duplicates. | `biller/integration/BillerGatewayFactory.java` |
| Observer-style events | Notify subscribers of committed outcomes without synchronous message delivery in settlement. | `notification/application/` and `eventbus/` |
| Repository | Keep account domain operations separate from JPA persistence and locked reads. | `account/infrastructure/` |
| State | Encapsulate permitted transitions and terminal behavior in payment state objects. | `payment/domain/PaymentLifecycleStates.java` |

The [pattern catalogue](design-patterns.md) maps folders to tests and records
problems, code excerpts, AI suggestions and critiques.

## 3. Testing and results

The PostgreSQL-backed full Maven verification on the merged checkout recorded on
18 December passed **321 tests, with zero failures, errors or skips**. The
mock-server suite passed **4 tests**.
Checkstyle passed. The clean report measured **525 of 618 domain lines covered
(84.95%)**, exceeding the required 70%; the CI coverage script enforces strictly
greater than 70%. These figures are from local verification.

There is one PostgreSQL integration test for each of the eight hard cases:
duplicate submission, slow ElectroCo, AquaCo refusal/refund, competing payments,
SMS outage, duplicate callback, conflicting settlement and a new biller. The
[hard-case table](financial-hard-cases.md) maps each case to its test. Some
scenarios mock catalog, fraud and limits; a separate integration test covers a
complete registration-to-settlement flow. Three test-first, implementation and
cleanup commit sequences for mock-biller features are documented in
[TDD evidence](tdd-evidence.md).

## 4. Pipeline and deployment

On pushes and pull requests the GitHub Actions workflow checks out the code,
starts PostgreSQL, builds/lints/tests with Maven, tests the mock servers, reports
and enforces domain coverage, uploads the JaCoCo artifact, validates the Compose
release file and builds application, mock and seed images. A push to `main`,
after successful CI, is configured to deploy those images to an online
self-hosted runner labelled `paylink-deploy`. The deployment script waits for the
database, billers and app to be healthy, loads demo data and checks the health
endpoint. The README gives image rollback steps and notes that image rollback does
not undo migrations.

The full stack was tested locally from a fresh database and all three biller
payments completed. A release-tag switch preserved test data; the test tags used
identical image contents, so older-version schema compatibility remains unproven.
The workflow ran on `main` using a registered Windows self-hosted runner; its
deployment job completed successfully on 18 December. The [deployment comparison](deployment-comparison.md)
compares the laptop with a VM and managed containers; no cloud deployment was made.

## 5. Lessons from AI-assisted work

The [prompt log](prompt-log.md) has **48 entries**: **12** have an explicit
`Rejected` verdict and **5** have a `Fixed` verdict. The rejected entries include
five design-review exercises, five development corrections and two earlier
rejections. The log also covers Accounts, Ledger and Wallet reviews.

AI helped draft contracts, tests, documentation and integration code, but review
and execution found concrete problems: a mock initially failed to read chunked
HTTP requests; deployment seeded the database before migrations completed; and a
proposed first-match fee strategy would have hidden ambiguous pricing rules. The
first two were corrected and rerun. Explicit checks, transaction
boundaries, precise logs and human review are necessary before accepting output.

## 6. Remaining work and limits

- Record the required eight-minute video: successful payment, failed payment and
  refund, and pipeline deployment. No video is claimed here.
- Rehearse rollback with different application releases to check compatibility.
- Measure the performance targets under representative load; the architecture
  analysis is not a benchmark. Clarify real ElectroCo signing and escaping rules
  before replacing the mock contract with a provider integration.
