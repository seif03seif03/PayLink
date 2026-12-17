# Payment API (T7.1)

The payment routes require a bearer JWT signed with HS256. Configure
`paylink.security.jwt-secret` to at least 32 UTF-8 bytes. The JWT subject is the account UUID;
the `roles` claim is a list containing `CUSTOMER`, `AGENT`, `SUPPORT`, or `ADMIN`. Coordinate
the secret and token format with the shared authentication implementation before deployment.
With no adequate secret, bearer tokens are rejected.

The account-based payment API is the only HTTP payment-initiation path. Clients of the previous
`POST /api/payments/quotes` route must move to `/api/payments/inquiries` and submit its quote to
the account-based `POST /api/payments` route. The existing wallet top-up and agent-cash routes
remain separate. The legacy payment service is retained for existing payment records and their
biller callbacks; it no longer exposes its own payment-creation route.

The account-based flow still requires the production Accounts and Wallet implementations. The
current owner-based Wallet adapter expects a legacy payment record and is not a compatible
substitute for a new account-based payment hold. Tests use an explicit test adapter until the
team integrates Nada's modules; do not treat the passing API tests as proof of live funding.

* `POST /api/payments/inquiries`: submit `billerCode`, `serviceCode`, `customerInputs`, and,
  for an agent acting for a customer, `customerAccountId`. The response is a server-priced quote.
* `POST /api/payments`: submit the quote's `quoteId`, `billerCode`, `serviceCode`, the same
  `customerInputs`, and, for an agent, `customerAccountId`. Supply `Idempotency-Key` in the
  request headers. Exact replays return the original result; a conflicting reuse returns 409.
* `GET /api/payments/{paymentId}`: a customer can see their payment and the initiating agent can
  see their agent payment. Other customers or agents receive 404.
* `GET /api/payments/search?reference=...`: SUPPORT or ADMIN can look up a payment. The response
  includes status history, the consumed quote's biller, service and financial amounts, and each
  notification's channel, status and creation time. It excludes notification messages and
  recipient identifiers. Support access is audited before the result is returned; the endpoint
  returns 503 when an Audit adapter or the server-side payment details are unavailable.

Requests must not contain client-authoritative amounts, fees, or totals. Ledger entries and
masked customer phone numbers are not yet included: they require the team's Ledger and Account
read contracts and implementations. An empty notification list means no notification records
were found; it does not itself mean a notification was delivered.
