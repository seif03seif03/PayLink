# Phase 2 Contract Review Packet

**Prepared by:** Seif Mohamed  
**Branch:** `feature/seif-phase2`  
**Status:** T0.1 complete; T0.2 and T0.3 await owner confirmation.

## Review request: Nada — Accounts, Wallet, and Audit

Please confirm that the adapter implementations will meet these requirements:

1. `WalletPort.hold`, `capture`, and `release` are idempotent by `operationId` and never create duplicate ledger entries.
2. `CaptureFundsCommand` creates immutable entries for the captured customer hold, PayLink fee income, and optional agent commission. The total capture remains `billAmount + feeAmount`; commission is a distribution of the fee, not an additional customer debit.
3. A non-zero `agentCommission` requires `agentAccountId`; zero commission is valid when no agent participated.
4. `release` succeeds at most once per payment and Payment Processing does not mark a payment `REFUNDED` until that release commits.
5. `AccountPort.blockUntil` persists the supplied expiry and does not create a separate Fraud account-status model.
6. `AuditPort.record` is idempotent by `operationId` and can record payment-related actions without Payment Processing accessing audit persistence.

## Review request: Ahmed — Catalog, Gateway, callbacks, and reconciliation

### Confirmed catalog mapping

Ahmed's `BillerService` already supplies the fields required by `BillerServiceDefinition`: service UUID, biller/service codes, active state, and minimum/maximum amounts. `ServiceInputField` supplies name, required flag, field type, and regex.

Full validation details (`minLength`, `maxLength`, `minValue`, `maxValue`, and display order) deliberately remain inside Ahmed's Catalog module. Payment Processing invokes `BillerCatalogPort.validateInputs` and therefore does not depend on Ahmed's JPA entity shape.

### Required gateway and resolution behavior

1. `BillerGatewayPort.inquire` and `submit` map provider protocol details to the shared immutable types; no JPA entity crosses the boundary.
2. Live-biller timeout maps to `ProviderOutcomeType.UNKNOWN`, never `FAILED`.
3. `PaymentSubmission.billAmount` excludes the PayLink fee.
4. Callbacks are authenticated and deduplicated by provider event ID before a `PaymentResolution` is submitted.
5. Reconciliation uses `PaymentResolution` with `ResolutionSource.RECONCILIATION` and a durable, unique evidence identifier.
6. `queryStatus` uses PayLink's payment reference and only definitive provider evidence may resolve `UNKNOWN`.

## Findings and next actions

| Item | Finding | Action |
| --- | --- | --- |
| Catalog contract | Compatible with Ahmed's current `BillerService` and `ServiceInputField` domain types. | Ahmed confirms the mapping in T0.3. |
| Wallet allocation | Capture allocation is defined but no Nada adapter is available locally. | Nada confirms in T0.2 before T5.2. |
| Authentication | `PaymentResolution` assumes the producer has authenticated callback evidence. | Ahmed documents/enforces this in the callback adapter. |
| Migrations | Ahmed owns existing `V401__catalog_tables.sql`. | Seif waits for reviewed merge before adding Phase 2 migrations. |
