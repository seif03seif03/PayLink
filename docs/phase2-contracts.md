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
- Percentage fee rules store the rate as a decimal fraction (1.5% is `0.0150`); the minimum is applied to the unrounded calculation and the final fee is rounded once. Tiered rules use the lower fee at or below the threshold and the upper fee above it. Effective windows are half-open: start inclusive, end exclusive.
- An active promotion for the service's biller overrides the computed fee to EGP 0.00. The fee-rule and promotion lookups for one quote use a consistent database snapshot.
- Fee, promotion, and limit changes create effective-dated versions. The prior version is closed at the new version's effective time in the same transaction; stored quote amounts are never recalculated. Fee calculation reads the database for each quote and has no cache to invalidate.
- `PaymentLimitRulePort` reads the effective verification-tier policy from Fees. Payment Processing checks account eligibility and single-payment minimum/maximum against the quoted bill amount, then calls `DailyPaymentLimitPort.reserve` before any wallet hold. The configured daily cap applies to bill amounts, not fee-inclusive totals.
- Daily usage is counted across `RESERVED` and `COMMITTED` operations for the Africa/Cairo business day. Reservations use an account-scoped database lock and stable operation ID so concurrent requests cannot exceed the cap and exact operation retries do not count twice. T5 payment lifecycle handling commits a reservation on successful completion and releases it on definitive failure; Unknown keeps the reservation while the hold remains unresolved.
- `WalletPort` commands use a stable `operationId`; repeat hold, capture, and release requests must be harmless.
- A hold always reserves the stored quote total: bill amount plus snapshotted fee.
- `CaptureFundsCommand` supplies bill, fee, optional agent, and commission allocations. Wallet owns the corresponding immutable ledger entries. Commission is 40% of the snapshotted actual fee and is zero for a zero fee.
- A first-seen payment request invokes `FraudCheckPort` and counts in its sliding window, including rejected requests. Exact idempotency replays return the original result and do not create a payment attempt; conflicting key reuse is recorded as a rejected attempt.
- `QuoteSnapshot` is immutable, contains canonical customer-input fingerprint and fee-rule evidence, and is consumed once only.
- Inquiry quotes expire after a configurable TTL, defaulting to five minutes. Their customer-input fingerprint is SHA-256 over UTF-8 key/value pairs sorted by key and encoded with length prefixes; raw customer inputs are not included in the quote snapshot.
- `QuotePort.save` persists the inquiry snapshot. `QuotePort.consume` atomically checks account, optional agent, biller, service, input fingerprint, expiry, and prior consumption before returning the stored snapshot and binding it to one payment ID. An account mismatch is reported as unavailable to avoid exposing another account's quote.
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
