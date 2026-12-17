# Phase 2 module contracts

The contracts in `com.paylink.contracts` contain no Spring, JPA, repository, or adapter dependency. A module consumes another module only through a port and immutable request/result types.

## Ownership

| Contract | Owner / implementer | Primary consumer |
| --- | --- | --- |
| `account.*`, `wallet.*`, `audit.*` | Nada's modules | Payment Processing, Fraud Checks |
| `catalog.*`, `biller.*` | Ahmed's Catalog and Biller Integration modules | Payment Processing |
| `payment.PaymentResolutionPort` | Seif's Payment Processing module | Ahmed's callbacks and Reconciliation |
| `payment.PendingPaymentNotifications` | Seif's Payment Processing module | Notifications recovery worker |
| `fee.*`, `fraud.*`, `notification.*` | Seif's modules | Payment Processing / notification adapters |
| `payment.PaymentOutcomeEvent` | Seif's Payment Processing module | Notifications and future subscribers |

## Database migrations

The default Flyway location contains V401–V417. V417 retains the provider inquiry reference on quote snapshots. The catalog scripts V401–V404 come from `origin/feature/ahmed-phase2` at `d098d73`. V405–V415 keep their original names and SQL. The incoming payment processing script now runs as [V416](../src/main/resources/db/migration/V416__payment_processing.sql).

| Payment data | Account-based flow | Owner-based flow |
| --- | --- | --- |
| Attempts | `payment_attempt` (V407) | `payment_record_attempt` (V416) |
| Idempotency | `payment_idempotency` (V410) | `payment_record_idempotency` (V416) |

The local integration branch `codex/ahmed-migration-compat` at `3aab105` pairs V416 with the corresponding `PaymentProcessingService` queries. Use that revision when integrating Ahmed's changes. Bringing back `V407__payment_processing.sql` would reintroduce the version collision and two incompatible table definitions. The two flows keep independent idempotency records, so route a payment through a single implementation.

Fresh PostgreSQL databases apply all 17 scripts. A database with this branch's V401–V415 history applies V416 and V417. A database that already recorded Ahmed's former V407 has a different schema and needs a separate data migration before it can use this history. Do not rewrite Flyway history to suppress that mismatch.

## Financial and event semantics

- `Money.of` validates API-supplied EGP values to at most two decimal places; `Money.rounded` is the only calculation boundary that applies `HALF_UP`. Never pass `double` or `float`.
- Percentage fee rules store the rate as a decimal fraction (1.5% is `0.0150`); the minimum is applied to the unrounded calculation and the final fee is rounded once. Tiered rules use the lower fee at or below the threshold and the upper fee above it. Effective windows are half-open: start inclusive, end exclusive.
- An active promotion for the service's biller overrides the computed fee to EGP 0.00. The fee-rule and promotion lookups for one quote use a consistent database snapshot.
- Fee, promotion, and limit changes create effective-dated versions. The prior version is closed at the new version's effective time in the same transaction; stored quote amounts are never recalculated. Fee calculation reads the database for each quote and has no cache to invalidate.
- `PaymentLimitRulePort` reads the effective verification-tier policy from Fees. Payment Processing checks account eligibility and single-payment minimum/maximum against the quoted bill amount, then calls `DailyPaymentLimitPort.reserve` before any wallet hold. The configured daily cap applies to bill amounts, not fee-inclusive totals.
- Daily usage is counted across `RESERVED` and `COMMITTED` operations for the Africa/Cairo business day. Reservations use an account-scoped database lock and stable operation ID so concurrent requests cannot exceed the cap and exact operation retries do not count twice. T5 payment lifecycle handling commits a reservation on successful completion and releases it on definitive failure; Unknown keeps the reservation while the hold remains unresolved.
- `WalletPort` commands use a stable `operationId`; repeat hold, capture, and release requests must be harmless.
- A hold always reserves the stored quote total: bill amount plus snapshotted fee.
- For an agent payment, the agent funds the hold and is subject to account status, velocity and daily limits (D-06). The customer owns the quote, idempotency key and notification destination. A direct payment uses the customer account throughout.
- `CaptureFundsCommand` supplies bill, fee, optional agent, and commission allocations. Wallet owns the corresponding immutable ledger entries. Commission is 40% of the snapshotted actual fee and is zero for a zero fee.
- A first-seen payment request invokes `FraudCheckPort` and counts in its sliding window, including rejected requests. Exact idempotency replays return the original result and do not create a payment attempt; conflicting key reuse is recorded as a rejected attempt.
- Keys must be nonblank and at most 255 characters. Legacy fingerprints remain valid for ordinary biller and service codes. Codes containing a vertical bar use length-prefixed fields so distinct requests cannot share an ambiguous encoding. Rejections are searchable by payment ID and reference using their stored reason and creation time.
- `QuoteSnapshot` is immutable, contains canonical customer-input fingerprint and fee-rule evidence, and is consumed once only.
- Inquiry quotes expire after a configurable TTL, defaulting to five minutes. Their customer-input fingerprint is SHA-256 over UTF-8 key/value pairs sorted by key and encoded with length prefixes; raw customer inputs are not included in the quote snapshot.
- `QuotePort.save` inserts a new snapshot and rejects duplicate IDs. `QuotePort.consume` atomically checks account, optional agent, biller, service, input fingerprint, expiry, and prior consumption before returning the stored snapshot and binding it to one payment ID. An account mismatch is reported as unavailable to avoid exposing another account's quote. Before reserving capacity, initiation checks that the same catalog service is still active. Disabling it leaves already held payments and exact replays unchanged.
- `UNKNOWN` retains the hold. Only an authoritative `FAILED` resolution can begin release, exactly once, before `REFUNDED`.
- `PaymentResolution.sourceEventId` is unique callback or reconciliation evidence. Payment Processing deduplicates it before changing state.
- Publish `PaymentOutcomeEvent` inside the settlement transaction. Spring delivers it to Notifications after commit. The payment ID is the stable event ID for the one definitive outcome.
- The catalog maps Ahmed's JPA entities to `BillerServiceDefinition`; it never exposes those entities across a module boundary.
- Catalog owns complete dynamic-input validation. `InputFieldDefinition` is descriptive only; Payment Processing calls `BillerCatalogPort.validateInputs` rather than reimplementing field-length or numeric-range rules.

## Audit integration

Catalog administration writes both its existing catalog history and the shared Audit record in the same transaction. Fee, limit, and promotion administration records the administrator and configuration version in the same transaction as the change. The existing wallet adapter records each ledger and financial entry through Audit, and the account-based payment execution store records state transitions. Reconciliation records the authenticated request before processing because payment resolutions may commit in separate transactions. Automated state and settlement events use a system actor; non-UUID catalog or reconciliation subjects are retained in the reason until Accounts defines their mapping. Nada's future Account, Wallet, Ledger, and Audit integration still needs end-to-end validation with her implementations.

## Required alignment

1. Nada implements idempotent wallet operations and respects the supplied velocity-block expiry.
2. Ahmed maps live-biller timeouts to `UNKNOWN`, uses payment reference for status queries, authenticates callbacks before creating a `PaymentResolution`, and submits only bill amount—not PayLink's fee—to billers.
3. Payment Processing validates and snapshots `FeeQuote`, calls fraud before `WalletPort.hold`, and applies all provider/reconciliation outcomes through the state machine.
4. Notifications create an SMS and, when a push token exists, a push record for each Completed or Failed outcome. The first attempt runs independently of payment state. Each failed channel retries up to three times, then becomes `UNDELIVERED`.
5. Spring Events can carry `PaymentOutcomeEvent` now; a later broker migration must preserve this shape.

## Notification integration

V412 stores the next attempt time for pending deliveries. The worker polls up to 100 due rows every five seconds (`paylink.notifications.poll-delay=PT5S`). Each failure schedules the next attempt one minute later by default (`paylink.notifications.retry-delay=PT1M`). Successful and exhausted deliveries have no deadline.

The unique event/channel key handles duplicate creation. Each worker locks a notification and checks its deadline again before calling the mock provider. The provider call and database commit are separate operations. A crash between them can repeat a send, so a future external provider should deduplicate on the stable notification ID.

Spring defers transactional events until commit and discards rolled-back events. Outside a transaction, publish only committed outcomes. V414 adds the biller and bill amount to unchanged default completion templates. Rendered messages longer than 2,000 characters are shortened with an ellipsis. Payment history retains the full provider reason.

V415 stores a notification deadline in the settlement transaction. The listener clears it only after channel records have committed. If the event is lost, the next poll after one minute claims up to 100 overdue outcomes and rebuilds each event from the original Completed or Failed transition. An unacknowledged claim becomes eligible again one minute later. Recovery reuses the payment ID as the event ID and never invokes the wallet. Payments settled before V415 do not trigger historical sends.

## Payment execution

Payment initiation takes the customer input map and recomputes the inquiry fingerprint. V413 stores those inputs in the payment database until submission is claimed. Treat the temporary rows as customer data. The claim removes them and commits the SentToBiller transition before calling the gateway. A crash after claim can leave an unsent payment awaiting status evidence. Recovery queries by reference and never blindly resubmits.

The worker polls every 250 ms by default (`paylink.execution.poll-delay`). A pending response stays SentToBiller until the ten-second deadline. Timeouts become Unknown. The database tracks the next query at 1, 5 and 15 minutes from Unknown. Claiming a query advances its schedule, so a crash during a query can consume that slot. After the last slot, funds stay held for authoritative evidence.

The gateway and reconciliation adapters must validate evidence before calling `PaymentResolutionPort`. Use globally unique source event IDs and report missing settlement entries as unresolved. The first definitive decision is persisted before wallet settlement. Later conflicting evidence is retained without reversing that decision. Wallet operations must honor their stable operation IDs on recovery. Failure history records Failed then Refunded, while the notification describes the failure.

Wallet settlement runs immediately after the decision commits. The worker retries an unsettled decision after five seconds, preserving the decision and operation IDs. A failed initial claim also waits five seconds before retrying so later payments can advance.

The mock providers accept requests locally and log only the channel and notification ID. To simulate an outage set `paylink.notifications.mock.sms-available` or `paylink.notifications.mock.push-available` to `false`. Both default to `true`. Use `paylink.notifications.mock.without-push` for a comma-separated list of account UUIDs without a device token. By default all mock accounts have a token.
