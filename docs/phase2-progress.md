# PayLink Phase 2 Progress

**Owner:** Ahmed Tamer
**Working branch:** `feature/ahmed-phase2`
**Scope:** Biller Catalog, Biller Integration, Reconciliation, and their shared infrastructure

## Status

The Ahmed-owned Phase 2 modules are implemented on this branch. The remaining
end-to-end dependency is an implementation of `PaymentResolutionPort` in the
Payment Processing module. Callback resolution, durable biller jobs, and
reconciliation are deliberately not enabled by default until that port is
wired in; these modules must not bypass Payment Processing's state machine.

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

## Remaining integration and verification

- [ ] Implement and wire `PaymentResolutionPort` from the Payment Processing
  module. Until then, callback processing reports unavailable integration and
  scheduled jobs/reconciliation must remain disabled.
- [ ] Confirm the shared event/audit contracts with the owning modules; this
  branch persists catalog audit records directly and publishes settlement
  alerts, but does not define a cross-module event schema.
- [ ] Run Flyway migrations `V401`–`V404` against PostgreSQL 17. Local Docker
  is unavailable, and H2 tests do not validate PostgreSQL-specific SQL.
- [ ] Run CI/full verification with Java 25. The local machine only has Java
  21; local validation therefore uses a compiler-release override.
- [ ] Complete cross-module end-to-end and load tests once Payment Processing
  is available. The branch does not claim the 100 payments/second NFR or
  coverage target as verified.

## Validation record

- `mvnw -Dmaven.compiler.release=21 clean verify`: passed; 28 tests, 0
  failures/errors/skips, and zero Checkstyle violations.
- Targeted adapter, monitor-isolation, and reconciliation tests: passed.
- Not verified: Java 25 CI, live PostgreSQL migrations, and cross-module
  payment resolution.

## Runtime configuration

`BILLER_JOBS_ENABLED` and `RECONCILIATION_SCHEDULE_ENABLED` default to `false`.
Configure PostgreSQL, the JWT secret, provider base URLs/tokens, ElectroCo v2
signing secret, TopUpNet callback secret, and settlement-file directory before
enabling production integration. See the Phase 2 configuration section in the
README.
