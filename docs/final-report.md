# PayLink final report

**Project:** PayLink bill payment and wallet backend  
**Team:** Seif Mohamed, Nada Mostafa and Ahmed Tamer  
**Verification date:** 18 December 2026

## 1. Project overview

PayLink is a Java 25 and Spring Boot backend for paying mock electricity, water and mobile top-up bills using a digital wallet. Its main responsibilities are account and wallet management, a biller catalog, fee and commission calculation, payment processing, integration with billers, notifications and reconciliation. The application also records ledger movements and audit information. PostgreSQL stores persistent data, and Flyway applies schema migrations.

Three mock billers are supplied: ElectroCo, AquaCo and TopUpNet. They allow the application to exercise different provider protocols without sending real payments. The REST API is described through OpenAPI at `/v3/api-docs` and can be explored with Swagger UI. Docker Compose starts the database, application and mock services for local use.

Correctness of money is the main design concern. PayLink must avoid duplicate charges and negative wallet balances, preserve evidence of each movement, and distinguish a confirmed refusal from an uncertain provider response. The implementation therefore combines server-side quotes, idempotency keys, wallet holds, controlled payment states and reconciliation.

## 2. Architecture and payment flow

### 2.1 Structure and ownership

The application uses a modular monolith: business capabilities are organized into domain, application and infrastructure packages within one deployable application. Account and wallet components manage customers, balances and ledger operations. Catalog components describe available billers and services. Payment processing coordinates the quote, checks, funds hold and provider request. The biller integration module translates the shared payment contract into each provider's format. Fees, notifications and reconciliation have their own responsibilities and persistence boundaries.

The architecture decisions in `/docs/adr/` compare a modular monolith with alternative service arrangements, synchronous calls with event-based communication, and approaches to data ownership. The selected structure keeps financial operations close together and avoids the operational overhead of a fully distributed system. It also means the local application and database remain common failure domains, and package boundaries require discipline because logical database ownership is not enforced by separate databases.

### 2.2 Payment lifecycle

A customer registers, receives a wallet and can add funds through a simulated top-up. The customer selects a biller and service, then requests an inquiry. PayLink stores a server-side quote containing the amount and calculated fee. The subsequent payment references that quote and includes an idempotency key, which lets a repeated request return the same payment instead of creating a second charge.

The payment service checks the request and available funds, places a wallet hold and calls the appropriate biller. On confirmed success, the hold is captured and the payment is completed. On a confirmed refusal, the hold is released and the failure can be reported to the customer. If the provider times out, the outcome is UNKNOWN and the hold remains in place until definitive evidence is available. This avoids returning funds for a payment the biller might already have accepted.

### 2.3 Events and service evolution

Terminal payment outcomes are written to a PostgreSQL-backed event bus in the settlement transaction. Notifications and Reconciliation receive independently acknowledged deliveries. Notification processing creates durable work for the relevant channel, while reconciliation creates a settlement worklist. This arrangement avoids coupling settlement to immediate notification delivery and allows a failed consumer to retry without undoing a successful payment.

The event bus provides at-least-once delivery. Consumers therefore need idempotent handling because a crash can lead to another delivery. The design improves recovery from consumer failure, but the app and database still run as a single local stack. Generic account notifications and settlement-file scheduling remain in-process. The polling implementation and shared database also need measurement before a throughput target can be claimed.

### 2.4 ElectroCo API v2 change

ElectroCo v2 uses different field names, integer piasters on the wire and signed requests. Its adapter converts between provider fields and PayLink's internal contract, including conversion between decimal EGP and integer piasters. The mock protocol uses HMAC-SHA256 signatures for inquiry, payment and status requests. Provider-specific changes stay in the ElectroCo production adapter, with corresponding mock and test updates; payment, wallet and other business modules retain their shared contracts. The exact five-file change scope and verification commands are recorded in `docs/electroco-v2-change.md`.

## 3. Design pattern catalogue

| Pattern | Application in PayLink | Benefit |
| --- | --- | --- |
| Strategy | Fee strategies calculate fixed, percentage, tiered and promotional charges. | Pricing rules can be selected and tested separately. |
| Adapter | Biller adapters convert provider-specific requests and responses to a common gateway contract. | Provider changes are contained at the integration boundary. |
| Factory-style registry | The biller gateway registry selects a provider by normalized biller code and rejects duplicate registrations. | Payment processing can use a gateway without selecting concrete adapter classes. |
| Observer-style events | Payment outcomes are delivered to notification and reconciliation subscribers. | Follow-up processing is decoupled from settlement. |
| Repository | Account persistence and locked reads are handled behind repository interfaces. | Domain operations remain separate from JPA details. |
| State | Payment lifecycle state objects define permitted transitions and terminal behavior. | Transition rules are centralized and easier to verify. |

The pattern catalogue in `docs/design-patterns.md` maps each pattern to its folders and tests. It also describes the problem, initial code, AI refactoring suggestion, critique and final implementation. The extra State pattern makes payment lifecycle behavior explicit alongside the five required patterns. A key review lesson was to reject abstractions that obscure business rules: for example, silently choosing the first matching fee strategy could conceal conflicting configuration.

## 4. Testing and quality results

A PostgreSQL-backed full Maven verification on the merged checkout passed **321 tests with zero failures, errors or skips** on 18 December 2026. The mock-biller suite passed **4 tests**, and Checkstyle passed. JaCoCo reported **525 of 618 domain lines covered, or 84.95%**. The pipeline checks that domain coverage is strictly greater than 70% and publishes the coverage report as an artifact. These figures are from local verification; they are not load-test results.

The eight hard cases from the brief have automated PostgreSQL integration coverage:

1. A repeated payment request creates one hold and one provider submission.
2. A slow ElectroCo response leaves the payment UNKNOWN and its funds held.
3. An AquaCo refusal releases the hold and triggers customer notification work.
4. Competing payments cannot overdraw the same wallet.
5. An SMS outage does not undo a completed payment, and failed notifications are retried and marked undelivered.
6. A duplicate authenticated TopUpNet callback captures funds only once.
7. A settlement entry conflicting with a refunded payment creates a reconciliation difference.
8. A new test biller adapter can be added without changing payment or wallet logic.

The hard-case suite exercises payment execution, wallet, ledger, audit, notification and reconciliation with PostgreSQL and local mock billers. Some catalog, fraud and limit decisions are mocked; a separate complete-flow integration test covers registration, top-up, inquiry, fees, checks and settlement with the real application modules. This distinction keeps the test results clear about the boundaries they actually exercise.

Three mock-biller features have documented test-first sequences: an initially failing test commit, an implementation commit and a cleanup commit. They cover ElectroCo refusal, AquaCo refusal and retention of the AquaCo biller reference in status responses. Commit identifiers and focused test commands are listed in `docs/tdd-evidence.md`; the hard-case mapping is in `docs/financial-hard-cases.md`.

## 5. Pipeline and local deployment

GitHub Actions runs on pushes and pull requests. The build job starts PostgreSQL, checks out the repository, configures Java 25, runs Maven verification and mock-biller tests, checks domain coverage, uploads the JaCoCo report, validates the release Compose configuration and builds application, mock-biller and seed images. These checks make compilation, style, tests and image construction visible in each workflow run.

After a successful build on `main`, the deployment job targets a self-hosted runner labelled `paylink-deploy`. On the Windows deployment host, Git Bash is placed on the runner's PATH and Docker Desktop supplies the container runtime. The deployment script starts the database, billers and application, waits for healthy services, loads demo data and checks the application's health endpoint. On 18 December 2026 the `main` deployment job completed successfully on the registered runner.

The release stack was also exercised locally from a fresh database, with successful payments through ElectroCo v2, AquaCo and TopUpNet. The documented rollback uses release image tags and Compose to return to a chosen image set. A tag switch preserved test data in verification; because those test tags had identical image contents, the check did not establish compatibility between different application releases or reverse database migrations. The runner, host and Docker engine must be available for future local deployments.

## 6. Quality trade-offs and deployment choices

The modular monolith uses in-process calls for validation and financial coordination, avoiding service-to-service network hops. The event bus adds database writes and polling, and an external biller call may still delay payment completion. PostgreSQL contention, queue age and provider latency are important measurements. No representative throughput or latency benchmark is claimed by this report.

Durable event records and separate subscriber acknowledgements improve recovery when notification or reconciliation handling fails. At the same time, a single application instance and PostgreSQL database can interrupt the whole local service, and there is no dead-letter queue for a repeatedly failing event. A production design would need operational monitoring, backups and a tested recovery process.

The deployment comparison considers three choices. The team laptop with Docker Compose has no cloud subscription for the stack and is convenient for demonstrations, but depends on the laptop's power, network and maintenance. A virtual machine is a close fit for the existing Compose arrangement but adds hosting costs and leaves the team responsible for the operating system, database and backups. Managed containers with a managed database offer more flexible scaling and reduce some host administration, but introduce additional service costs and deployment complexity. The detailed comparison and assumptions are in `docs/deployment-comparison.md`.

## 7. Lessons from AI-assisted work

The prompt log contains **48 entries**, including **12 with a Rejected verdict** and **5 with a Fixed verdict**. Entries cover design, tests, Accounts, Ledger, Wallet, event processing and deployment. The log records examples where suggestions were useful and where review or execution led to correction.

AI helped draft contracts, tests, documentation and integration code. Its output still required verification against the actual project and payment rules. One mock initially failed to read chunked HTTP requests, and an early deployment sequence attempted to seed data before migrations completed; both issues were corrected and rerun. A suggested first-match fee strategy was rejected because it could hide ambiguous pricing rules. These examples show why generated code needs clear acceptance criteria, meaningful tests, review of transaction boundaries and careful checking of failure behavior.
