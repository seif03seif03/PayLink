# Nada Mostafa — Phase 2 Task Tracker

Implementation order: Audit → Accounts → Ledger → Wallet.

Statuses: NOT STARTED, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTED, REVIEWED, COMPLETED.
Tasks are COMPLETED only after tests, acceptance criteria, regression checks, and review pass.

## Module 1: Audit

### AUD-01 — Define audit record and persistence — COMPLETED
- Purpose: establish the immutable audit data model and append-only database persistence.
- Scope: validate audit commands; persist actor, payment/ledger references, action, reason, timestamp, operation ID, and before/after metadata; enforce operation idempotency; prevent updates and deletes.
- Dependencies: Nada-owned audit contract alignment; agreed JPA/Flyway baseline. The Seif branch documents the contract and Ahmed/Seif branches establish JPA/Flyway/PostgreSQL/H2 conventions, but neither branch is integrated into `develop` yet.
- Expected behavior: valid records append once per operation ID; invalid required data is rejected; attempted mutation/deletion is refused; audit persistence participates in the caller's transaction.
- Tests: validation unit tests; repository/persistence tests for insert, duplicate operation ID, metadata, and immutable update/delete behavior.
- Acceptance: schema and model agree; persistence is append-only; test evidence covers normal, invalid, duplicate, and mutation cases.
- Complexity: Medium. Risk: shared contract gaps and migration numbering must be checked against integrated team branches.
- Likely files: `pom.xml`; `src/main/java/com/paylink/contracts/audit/*`; `src/main/java/com/paylink/audit/domain/*`; `src/main/java/com/paylink/audit/infrastructure/*`; `src/main/resources/db/migration/*`; `src/test/java/com/paylink/audit/*`.
- Deliverable: validated audit command/model and append-only persistence with focused tests.
- Test evidence: expected RED observed for the missing `AuditRecord` type and, separately, the missing entity/repository. Four domain tests and three H2 persistence tests pass. Full `mvnw -B verify` passes: 9 tests, 0 failures/errors, and 0 Checkstyle violations.
- Current deliverables: immutable domain record; JPA entity/repository; unique operation ID; Flyway V1 schema with update/delete rejection trigger; Postgres datasource and Hibernate validation settings; H2 test setup.
- PostgreSQL 17 verification: Docker Compose started the app; Flyway applied V410 successfully; Hibernate validated the schema; the app started. Inserted `audit-trigger-check`; PostgreSQL rejected both UPDATE and DELETE with `audit records are append-only`. The row remains as immutable test evidence.
- Review: checked schema/domain/entity column alignment, unique operation ID enforcement, immutable JPA mapping, and database mutation trigger. Full verification passed after final dependency changes.
- Integration note: V410 follows the Phase 2 migration sequence V401–V409 used by teammate branches. Align the AuditPort consumer contract before starting AUD-02.
- Definition of done: implementation, RED/GREEN evidence, 9 passing regression tests, PostgreSQL 17 migration/trigger verification, and review complete.

### AUD-02 — Implement idempotent audit writer — NOT STARTED
- Purpose: expose the approved `AuditPort` implementation to other modules.
- Scope: application service and adapter; stable operation-ID handling; transactional write behavior.
- Dependencies: AUD-01.
- Expected behavior: retries of one operation are harmless; persistence failure propagates so the caller can roll back.
- Tests: first-write, duplicate-write, invalid-command, and persistence-failure unit/integration cases.
- Acceptance: adapter satisfies the shared port and does not hide failures.
- Complexity: Medium. Risk: final port shape may change during integration.
- Likely files: `src/main/java/com/paylink/audit/application/*`, `src/main/java/com/paylink/audit/infrastructure/*`, `src/test/java/com/paylink/audit/*`.
- Deliverable: tested `AuditPort` adapter.

### AUD-03 — Add audit lookup and module integration checks — NOT STARTED
- Purpose: support audit review by time, actor, payment, or operation.
- Scope: read-only query service/adapter and integration tests for transactional rollback with a caller.
- Dependencies: AUD-02.
- Expected behavior: queries return matching records in a stable order; failed audit writes do not leave a partial business operation.
- Tests: query filters, ordering, empty results, and rollback integration cases.
- Acceptance: approved query needs work without exposing persistence entities across the module boundary.
- Complexity: Medium. Risk: consumer-specific query needs should remain within the approved audit contract.
- Likely files: `src/main/java/com/paylink/audit/application/*`, `src/main/java/com/paylink/audit/infrastructure/*`, `src/test/java/com/paylink/audit/*`.
- Deliverable: reviewed query boundary and integration evidence.

