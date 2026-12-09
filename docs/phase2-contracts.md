# Phase 2 module contracts

The contracts in `com.paylink.contracts` contain no Spring, JPA, repository, or adapter dependency. A module consumes another module only through a port and immutable request/result types.

## Ownership

| Contract | Owner / implementer | Primary consumer |
| --- | --- | --- |
| `account.*`, `wallet.*`, `audit.*` | Nada's modules | Payment Processing, Fraud Checks |
| `catalog.*`, `biller.*` | Ahmed's Catalog and Biller Integration modules | Payment Processing |
| `payment.PaymentResolutionPort` | Seif's Payment Processing module | Ahmed's callbacks and Reconciliation |
| `fee.*`, `fraud.*`, `notification.*` | Seif's modules | Payment Processing / notification adapters |
| `payment.PaymentOutcomeEvent` | Seif's Payment Processing module | Notifications and future subscribers |

## Financial and event semantics

- `Money.of` validates API-supplied EGP values to at most two decimal places; `Money.rounded` is the only calculation boundary that applies `HALF_UP`. Never pass `double` or `float`.
- `WalletPort` commands use a stable `operationId`; repeat hold, capture, and release requests must be harmless.
- A hold always reserves the stored quote total: bill amount plus snapshotted fee.
- `CaptureFundsCommand` supplies bill, fee, optional agent, and commission allocations. Wallet owns the corresponding immutable ledger entries. Commission is 40% of the snapshotted actual fee and is zero for a zero fee.
- A first-seen payment request invokes `FraudCheckPort` and counts in its sliding window, including rejected requests. Exact idempotency replays return the original result and do not create a payment attempt; conflicting key reuse is recorded as a rejected attempt.
- `QuoteSnapshot` is immutable, contains canonical customer-input fingerprint and fee-rule evidence, and is consumed once only.
- `UNKNOWN` retains the hold. Only an authoritative `FAILED` resolution can begin release, exactly once, before `REFUNDED`.
- `PaymentResolution.sourceEventId` is unique callback or reconciliation evidence. Payment Processing deduplicates it before changing state.
- Publish `PaymentOutcomeEvent` only after commit. Notifications deduplicate by `eventId`, and delivery failure never changes payment state.
- The catalog maps Ahmed's JPA entities to `BillerServiceDefinition`; it never exposes those entities across a module boundary.
- Catalog owns complete dynamic-input validation. `InputFieldDefinition` is descriptive only; Payment Processing calls `BillerCatalogPort.validateInputs` rather than reimplementing field-length or numeric-range rules.

## Required alignment

1. Nada implements idempotent wallet operations and respects the supplied velocity-block expiry.
2. Ahmed maps live-biller timeouts to `UNKNOWN`, uses payment reference for status queries, authenticates callbacks before creating a `PaymentResolution`, and submits only bill amount—not PayLink's fee—to billers.
3. Payment Processing validates and snapshots `FeeQuote`, calls fraud before `WalletPort.hold`, and applies all provider/reconciliation outcomes through the state machine.
4. Notifications create one SMS and one push record per terminal outcome, attempt delivery once plus at most three retries, and never change payment state on failure.
5. Spring Events can carry `PaymentOutcomeEvent` now; a later broker migration must preserve this shape.
