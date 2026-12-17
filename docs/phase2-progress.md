# PayLink Phase 2 Progress

**Owner:** Ahmed Tamer
**Working branch:** `feature/ahmed-phase2`
**Scope:** Biller Catalog, Biller Integration, Reconciliation, and their shared infrastructure

## Status

The Ahmed-owned Phase 2 modules and the Payment Processing resolution handoff
are implemented on this branch. Callback resolution, durable biller jobs, and
reconciliation use `PaymentResolutionPort` and remain disabled by default so
they are enabled only after provider and settlement configuration is ready.

## Completed

### Biller Catalog

- [x] Catalog domain invariants, mutators, active biller/service queries, and
  stable input-field ordering.
- [x] Public catalog DTOs and API contract, customer browse/detail endpoints,
  and admin catalog management endpoints.
- [x] Dynamic input validation from persisted field metadata.
- [x] JWT `ADMIN` authorization for admin routes and transactional catalog
  audit records.
- [x] PostgreSQL schema migration `V401`, catalog audit migration `V402`, and
  H2-backed domain, API, and persistence tests.

### Biller Integration

- [x] Shared gateway contract and biller-code adapter factory.
- [x] ElectroCo REST v1 and v2 adapters; v2 converts piasters and signs
  canonical requests with HMAC-SHA256.
- [x] AquaCo XML/SOAP-style HTTP adapter and TopUpNet REST adapter.
- [x] Normalized provider outcomes, bearer-token configuration, and 10-second
  outbound call timeout.
- [x] TopUpNet callback authentication, five-minute replay window, and
  provider event-ID deduplication (`V403`).
- [x] Durable submit/re-query job queue with 1-, 5-, and 15-minute re-query
  offsets (`V404`); scheduler is opt-in.
- [x] Mock HTTP adapter tests for provider payloads, auth, ElectroCo v2
  signing, and piaster conversion.

### Reconciliation

- [x] Settlement batch/line persistence, strict CSV parsing, matching, and
  piaster-precision amount comparisons (`V403`).
- [x] Safe `UNKNOWN` resolution: only explicit settlement/refusal evidence
  resolves a payment; missing records remain `UNKNOWN` and are flagged for
  support.
- [x] Admin endpoint to ingest settlement files and retrieve stored reports.
- [x] Nightly file monitor with missing/malformed-file alerts and isolation so
  one biller's file-processing failure does not stop other billers.
- [x] Reconciliation parser, resolution, and monitor tests.

### Shared infrastructure

- [x] PostgreSQL/Flyway runtime configuration and Docker Compose datasource and
  provider-secret environment wiring.
- [x] H2 persistence tests; PostgreSQL remains the production database.
- [x] In-process Spring application event for settlement-file alerts.
- [x] ER diagram updated for the catalog and Phase 2 persistence tables.
- [x] Payment Processing implements and wires `PaymentResolutionPort` for
  callbacks, durable jobs, and reconciliation.

## Remaining integration and verification

- [ ] Confirm the shared event/audit contracts with the owning modules; this
  branch persists catalog audit records directly and publishes settlement
  alerts, but does not define a cross-module event schema.
- [x] Verified the combined V401–V416 chain on PostgreSQL 17.12. An upgrade
  from the team's V415 applied only V416 and preserved existing account data.
  The former owner-based payment script now uses payment_record_attempt and
  payment_record_idempotency. Use V405–V415 from the team branch when integrating.
- [ ] Run hosted CI. Local Java 25 verification of the compatibility branch passed.
- [ ] Run cross-module end-to-end and load tests against PostgreSQL and the
  configured provider integrations. The branch does not claim the 100
  payments/second NFR or coverage target as verified.

## Validation record

- `mvn -f tmp/isolated-pom.xml -Dmaven.compiler.release=21 verify`: passed;
  37 tests, 0 failures/errors/skips, and zero Checkstyle violations. Java 21
  was used with a compiler-release override because Java 25 is unavailable
  locally.
- Payment resolution now wires callbacks, durable jobs, and reconciliation;
  the full Spring context test suite passed.
- Java 25 compatibility branch verification passed all 37 tests. The combined
  migrations passed 41 database tests in the team workspace. Hosted CI and
  provider-backed end-to-end and load testing remain open.

## Runtime configuration

`BILLER_JOBS_ENABLED` and `RECONCILIATION_SCHEDULE_ENABLED` default to `false`.
Configure PostgreSQL, the JWT secret, provider base URLs/tokens, ElectroCo v2
signing secret, TopUpNet callback secret, and settlement-file directory before
enabling production integration. See the Phase 2 configuration section in the
README.
