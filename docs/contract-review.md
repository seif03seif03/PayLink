# Phase 2 Contract Review Packet

**Prepared by:** Seif Mohamed  
**Branch:** `feature/seif-phase2`  
**Status:** T0.1–T0.3 define this branch's integration baseline. Adapter alignment remains open.

## Review request: Nada — Accounts, Wallet, and Audit

Please confirm that the adapter implementations will meet these requirements:

1. `WalletPort.hold`, `capture`, and `release` are idempotent by `operationId` and never create duplicate ledger entries.
2. The payer is the agent for agent-assisted payments and the customer for direct payments. `CaptureFundsCommand` creates immutable entries for the payer's hold, PayLink fee income and optional agent commission. The total capture remains `billAmount + feeAmount`. Commission comes from the fee.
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
| Catalog contract | The local `origin/feature/ahmed-phase2` snapshot has a different `BillerCatalogPort` interface. | Align active-service lookup and input validation during integration. |
| Wallet allocation | Payment tests verify the payer, quoted amount, commission and operation IDs against a test adapter. | Verify the same behavior with Nada's ledger in T5.2. |
| Authentication | `PaymentResolution` assumes the producer has authenticated callback evidence. | Ahmed documents/enforces this in the callback adapter. |
| Migrations | Resolved for the combined V401–V416 chain. V407 and V410 retain the account-based tables. V416 adds separate owner-based tables. | Use the [compatible migration and queries](phase2-contracts.md#database-migrations) when integrating the incoming code. |
