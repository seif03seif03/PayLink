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

- `Money` is EGP normalized to two decimal places using `HALF_UP`; never pass `double` or `float`.
- `WalletPort` commands use a stable `operationId`; repeat hold, capture, and release requests must be harmless.
- A hold always reserves the stored quote total: bill amount plus snapshotted fee.
- `UNKNOWN` retains the hold. Only an authoritative `FAILED` resolution can begin release, exactly once, before `REFUNDED`.
- `PaymentResolution.sourceEventId` is unique callback or reconciliation evidence. Payment Processing deduplicates it before changing state.
- Publish `PaymentOutcomeEvent` only after commit. Notifications deduplicate by `eventId`, and delivery failure never changes payment state.
- The catalog maps Ahmed's JPA entities to `BillerServiceDefinition`; it never exposes those entities across a module boundary.

## Required alignment

1. Nada implements idempotent wallet operations and respects the supplied velocity-block expiry.
2. Ahmed maps live-biller timeouts to `UNKNOWN`, uses payment reference for status queries, and submits only bill amount—not PayLink's fee—to billers.
3. Payment Processing validates and snapshots `FeeQuote`, calls fraud before `WalletPort.hold`, and applies all provider/reconciliation outcomes through the state machine.
4. Spring Events can carry `PaymentOutcomeEvent` now; a later broker migration must preserve this shape.
