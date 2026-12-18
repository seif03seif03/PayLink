# ElectroCo API v2 change report

## Scope and baseline

The comparison baseline is deliverables commit `e5a0fe7`, immediately before
this change. That commit already contained partial v2 support: piaster conversion
and signatures on inquiry and payment. This change completes the v2 contract:
field names, responses and signing for status requests. The brief does not give
exact field names or a signing algorithm, so the mock contract below is the
project's explicit choice, not an instructor-supplied specification.

The exact changed files relative to `e5a0fe7` are:

| File | Purpose |
| --- | --- |
| `src/main/java/com/paylink/biller/integration/ElectroCoAdapter.java` | Translate v2 field names and amounts and sign status queries; preserve the common gateway contract and v1. |
| `src/test/java/com/paylink/biller/integration/BillerAdaptersHttpTest.java` | Verify v2 request fields, piaster conversion and HMAC values for inquiry, payment and status; retain the other adapter checks. |
| `mock-billers/server.py` | Implement the chosen v2 mock protocol and verify signatures. Shared mock code remains compatible with AquaCo and TopUpNet. |
| `mock-billers/test_server.py` | Verify that an unsigned v2 status query is rejected and a correctly signed query succeeds. |
| `docs/electroco-v2-change.md` | This report. |

After committing, verify the list with:

```sh
git diff --name-status e5a0fe7 HEAD
```

Only the ElectroCo integration's production Java file changed. In particular,
there are no changes in the Account, Wallet, Ledger, Catalog, Fees, Payment,
Notification or Reconciliation production packages, or in the shared contracts.
The mock server is shared test infrastructure, not a production business module;
the changed paths are conditional on the ElectroCo v2 protocol. This comparison
does not claim the earlier partial v2 implementation was made in this change.

## Contract and translation

All requests use `Authorization: Bearer <token>` and v2 requests additionally
use the hexadecimal HMAC-SHA256 of the UTF-8 canonical text in the
`X-PayLink-Signature` header. Customer inputs are ordered by key and joined as
`key=value` pairs separated by `&`. The shared secret must be configured.

| Request | V2 body or path | Canonical signature input |
| --- | --- | --- |
| Inquiry | `POST /v2/inquiries`: `service_code`, `customer_inputs` | `INQUIRY\n<service_code>\n<sorted inputs>` |
| Payment | `POST /v2/payments`: `payment_reference`, `biller_reference`, `amount_piasters`, `customer_inputs` | `<payment_reference>\n<biller_reference>\n<amount_piasters>\n<sorted inputs>` |
| Status | `GET /v2/payments/<payment_reference>` | `STATUS\n<payment_reference>` |

V2 response fields use `payment_reference`, `biller_reference`, `customer_name`,
`amount_piasters` and `event_id` where applicable. The adapter translates them
to the existing internal provider model. Amounts are integer piasters on the wire
and EGP decimals inside PayLink: for example, 10.25 EGP becomes 1025 piasters;
2550 piasters becomes 25.50 EGP. Fractional piasters are rejected. The newline
notation in the table denotes actual line-feed characters. This simple mock
canonicalization does not define escaping for `&`, `=` or line breaks in input
values; a real provider contract must define unambiguous encoding.

## Verification

- `BillerAdaptersHttpTest` checks v2 request fields, exact HMAC signatures on
  all three requests, 10.25-to-1025 payment conversion, and 2550-to-25.50 inquiry
  conversion. It also checks that the integration request type rejects fractional
  piasters and that a status query requires a signing secret.
  `PaymentBillerBridgeTests` checks the shared integration boundary.
- The mock HTTP tests check rejection of an unsigned v2 status request.
- Run `ELECTROCO_PROTOCOL=v2 docker compose up --build` and then
  `python scripts/smoke-demo.py` to exercise all three billers. The mock verifies
  v2 inquiry and payment signatures during the ElectroCo flow.
- On 2026-12-18, the full PostgreSQL-backed `mvnw.cmd -B -o clean verify`
  passed, and the v2 Compose smoke check completed a payment through each of
  ElectroCo, AquaCo and TopUpNet. The invalid-input checks were added afterward
  and are verified by the focused adapter test run.
