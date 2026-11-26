# PayLink Requirements Pack (Phase 1)

| | |
|---|---|
| **Project** | PayLink: bill-payment and wallet backend |
| **Phase** | 1: Requirements, design, DevOps foundation |
| **Version** | 1.0 |
| **Team / authors** | Seif Mohamed (team leader), Nada Mostafa, Ahmed Tamer |
| **Product lead (Phase 1)** | Ahmed Tamer |

---

## 1. Problem summary

PayLink is an Egyptian company, similar to Fawry or Vodafone Cash, where customers pay utility bills (electricity, water, mobile top-up, internet) from a digital wallet, either through the mobile app or at an agent's terminal. PayLink earns a small service fee per payment and pays agents a commission.

Because PayLink holds customers' money, the core problem is **correctness with money**. A customer must never be charged twice, charged for a payment the biller never received, or end up with a negative balance. Every step of a payment (limits, inquiry, fee, fraud checks, hold, biller call, confirmation, notification, reconciliation) can fail, and the system must behave safely when it does.

The new backend must also be easy to extend with new billers (each with a different protocol) and ready for the busiest day of the month.

### 1.1 Scope

**In scope:** accounts and wallets, biller catalog, payment processing with life cycle, biller integration (ElectroCo, AquaCo, TopUpNet), fees and commissions, notifications, fraud checks, reconciliation, audit log, admin and support functions.

**Out of scope:** a polished UI (a simple web page or CLI is enough), real card processing (simulated), real SMS/push providers (mocked), NetCo daily batch integration (optional, see decision D-07).

---

## 2. Stakeholders

| Stakeholder | Role | Main interest |
|---|---|---|
| Customer | End user | Pay bills quickly; never lose money; clear messages |
| Agent | Shop owner with a PayLink terminal | Serve customers; earn commission correctly |
| Admin | PayLink operations | Manage billers, fees, limits; view business totals |
| Support employee | Customer service | Find payments, explain history, block or unblock accounts |
| Risk / compliance officer | Fraud and regulation | Enforce limits and velocity rules |
| Finance manager / auditor | Finance | Correct fee income, ledger integrity, audit trail, reconciliation |
| Biller (ElectroCo, AquaCo, TopUpNet, NetCo) | External partner | Receive correct payments quickly; settle daily |
| Regulator | External authority | Safe handling of customer funds |
| Development team / TA / instructors | Builders and graders | Maintainable, testable, deployable system |

---

## 3. Business rules (configuration values)

These values are stored in configuration (database), not hard-coded.

| Rule | Value |
|---|---|
| Daily payment limit | 5,000 EGP (BASIC), 30,000 EGP (VERIFIED) |
| Single payment min / max | 5 EGP / 10,000 EGP |
| Fee: electricity, water | Fixed 2.50 EGP |
| Fee: mobile top-up | 1.5% of amount, minimum 1 EGP |
| Fee: internet | 2 EGP up to 200 EGP, 4 EGP above |
| Promotion | Fee 0 for one chosen biller between configurable start and end dates |
| Agent commission | 40% of the service fee, credited when the payment completes |
| Velocity rule | More than 5 payments in 60 s blocks the account for 10 minutes |
| Biller timeout | 10 s for live billers, then the payment becomes Unknown |
| Unknown retries | Re-query after 1, 5 and 15 minutes, then wait for reconciliation |
| Notification retry | 3 retries, then Undelivered |
| Rounding | Exact decimals (never floating point), half-up to 2 decimals |

### 3.1 Payment life cycle (allowed transitions only)

| From | Event | To |
|---|---|---|
| Initiated | Fraud checks pass and funds sufficient | FundsHeld |
| Initiated | Fraud check fails or funds insufficient | Rejected |
| FundsHeld | Request sent to biller | SentToBiller |
| SentToBiller | Biller confirms | Completed |
| SentToBiller | Biller refuses | Failed |
| SentToBiller | No answer within timeout | Unknown |
| Unknown | Biller later confirms (callback, retry, settlement file) | Completed |
| Unknown | Biller later refuses, or reconciliation finds no payment | Failed |
| Failed | Hold released to wallet | Refunded |

Completed, Rejected and Refunded are final. A payment in Unknown is never refunded automatically.

---

## 4. Modules

| # | Module | Responsibility |
|---|---|---|
| 1 | Accounts and Wallet | Customers, agents, verification levels, wallets, ledger, holds, top-ups, refunds |
| 2 | Biller Catalog | Billers, services, required fields, min/max amounts, active or disabled |
| 3 | Payment Processing | Life cycle, idempotency, orchestration |
| 4 | Biller Integration | One adapter per biller; timeout, retry, callback handling |
| 5 | Fees and Commissions | Fixed, percentage, tiered, promotion fees; agent commission |
| 6 | Notifications | SMS, email, push with retry and templates |
| 7 | Fraud Checks | Blocked account, velocity and daily-limit rules as a chain |
| 8 | Reconciliation | Nightly settlement comparison and difference report |

---

## 5. Functional requirements

Priority uses MoSCoW: Must, Should, Could.

### 5.1 Accounts and Wallet

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-1 | A customer can register and starts with a basic verification level | Must | US-01 |
| FR-2 | A customer can be upgraded to verified, which raises limits | Should | US-02 |
| FR-3 | A customer can view available balance, held balance and transaction history | Must | US-03 |
| FR-4 | A customer can top up the wallet (simulated card or agent cash) | Must | US-04 |
| FR-5 | Every balance change creates a ledger entry; balances are computed from the ledger | Must | US-05 |
| FR-17 | An agent can pay on behalf of a customer and earns commission | Should | US-18 |
| FR-27 | A customer can request a refund of a completed payment; support approves it | Could | US-27 |

### 5.2 Biller Catalog

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-6 | An admin can add, edit and disable billers and services | Must | US-06 |
| FR-7 | A customer can see the list of billers and the input fields each requires | Must | US-07 |

### 5.3 Payment Processing

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-8 | A customer can run a bill inquiry and see amount, fee and total before paying | Must | US-08 |
| FR-9 | A customer can pay a bill from the wallet | Must | US-09 |
| FR-10 | A repeated request with the same idempotency key returns the original result | Must | US-10 |
| FR-11 | A payment follows the life cycle in section 3.1 and no other transitions | Must | US-11 |
| FR-12 | Funds are held before the biller is called and released if the payment fails | Must | US-09, US-14 |
| FR-13 | A payment that times out becomes Unknown and is re-queried by the retry rules | Must | US-13 |
| FR-18 | Payments above the single-payment or daily limit are rejected with a clear reason | Must | US-12 |
| FR-20 | Support can search a payment by reference and see its full history | Must | US-21 |

### 5.4 Biller Integration

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-14 | The system accepts asynchronous TopUpNet callbacks and ignores duplicates | Must | US-15 |
| FR-15 | The system supports at least 3 billers with different formats (ElectroCo, AquaCo, TopUpNet); NetCo optional | Must | US-16 |

### 5.5 Fees and Commissions

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-16 | Fees follow the rules in section 3, including the promotion period | Must | US-17 |
| FR-24 | An admin can edit fee and limit values without redeploying | Should | US-24 |

### 5.6 Fraud Checks

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-19 | More than 5 payments in 60 seconds blocks the account for 10 minutes | Should | US-19 |
| FR-21 | A support employee can block and unblock an account | Should | US-20 |

### 5.7 Notifications

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-22 | A customer receives an SMS and a push message on completion and on failure | Must | US-22 |
| FR-23 | Failed notifications are retried 3 times then marked undelivered | Should | US-23 |

### 5.8 Audit, reconciliation and reporting

| ID | Requirement | Priority | Story |
|---|---|---|---|
| FR-25 | Every money movement and admin action is written to an audit log | Must | US-25 |
| FR-26 | The system produces a daily reconciliation report from a settlement file | Should | US-26 |
| FR-28 | An admin can view daily totals: payments, fees, commissions, failures per biller | Could | US-28 |

### 5.9 Additional requirements added by the team

| ID | Requirement | Priority | Covered in |
|---|---|---|---|
| FR-29 | The system rejects a payment from a blocked account | Must | US-19, US-20 |
| FR-30 | The system releases the hold automatically when a payment becomes Failed | Must | US-14 |
| FR-31 | A payment in Unknown is never refunded automatically | Must | US-13, US-26 |
| FR-32 | A disabled or failing biller does not affect payments to other billers | Should | US-06, US-16 |

### 5.10 Priority summary

| Priority | Requirements |
|---|---|
| Must (19 from brief + FR-29, 30, 31) | FR-1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 18, 20, 22, 25, 29, 30, 31 |
| Should (7 from brief + FR-32) | FR-2, 17, 19, 21, 23, 24, 26, 32 |
| Could (2) | FR-27, 28 |

---

## 6. Non-functional requirements

Each requirement is measurable.

| ID | Quality | Requirement | How it is measured |
|---|---|---|---|
| NFR-1 | Correctness | Zero double charges and zero negative balances | Concurrency and duplicate-request tests (hard cases 1 and 4) |
| NFR-2 | Performance | At least 100 payments/second sustained for 1 minute against mock billers, after a 30-second warm-up and at a documented concurrency and container-resource limit | Versioned k6 or Locust report with the test profile, concurrency and resource limits |
| NFR-3 | Performance | 95% of payment API calls complete the PayLink-owned work in under 300 ms, measured from request receipt until the outbound biller call begins or a local result is returned | Load-test percentiles with the timing boundary instrumented and reported |
| NFR-4 | Resilience | A biller outage does not stop payments to other billers | Test with one mock biller down, others at 100% success |
| NFR-5 | Modifiability | Adding a biller requires a new adapter and configuration, without changing payment orchestration or existing biller adapters | Git diff for hard case 8 and the ElectroCo v2 change |
| NFR-6 | Auditability | 100% of money movements have an audit record (who, when, why) | Test comparing ledger entries with audit entries |
| NFR-7 | Testability | At least 70% line coverage on domain logic | Coverage report in CI |
| NFR-8 | Precision | All money uses exact decimal types, never floating point | Code review and rounding tests |
| NFR-9 | Deployability | A clean clone starts with `docker compose up` in under 5 minutes and the health check passes | CI pipeline |
| NFR-10 | Security | Biller calls, callbacks and admin endpoints are authenticated; no secrets in the repository | Security tests and secret scan in CI |

---

## 7. User stories

**Common assumptions** (see section 8 for decisions): A1 refund after Completed is a separate reversal flow; A2 velocity window is sliding 60 s and counts rejected attempts; A3 fees and limits live in the database; A4 an agent pays from the agent's own wallet; A5 verification is approved by an admin.

### Module 1: Accounts and Wallet

#### US-01: Register (FR-1, Must)
**As a** new customer, **I want to** register with my phone number, name and password, **so that** I can use a wallet and pay bills.

- **Preconditions:** The phone number is not already registered.
- **Postconditions:** A customer with level BASIC and an empty wallet (available 0.00, held 0.00) exists; an audit record is written.
- **Acceptance criteria:**
  - Given a new phone number and valid data, when I register, then the account is created with level BASIC and balance 0.00 EGP.
  - Given a phone number already registered, when I register, then I get a "phone already registered" error and no account is created.
- **Main flow:** 1) Customer submits the form. 2) System validates the fields. 3) System creates the customer and wallet. 4) System returns the customer ID.
- **Alternative flows:** A1) Invalid phone format: validation error. A2) Weak password: request rejected.
- **Business rules:** New accounts start BASIC (daily limit 5,000 EGP). One wallet per customer. Passwords are stored hashed.

#### US-02: Upgrade to verified (FR-2, Should)
**As a** customer, **I want to** upgrade my account to verified, **so that** my daily limit rises to 30,000 EGP.

- **Preconditions:** Account is BASIC and not blocked; an admin is available to approve.
- **Postconditions:** Level is VERIFIED; the audit log records who approved.
- **Acceptance criteria:**
  - Given a BASIC customer with an approved request, when the admin approves, then the level becomes VERIFIED and the daily limit is 30,000 EGP.
  - Given a rejected request, then the level stays BASIC and the customer is notified.
- **Main flow:** 1) Customer submits an upgrade request (simulated ID). 2) Admin reviews. 3) Admin approves. 4) System updates the level.
- **Alternative flows:** A1) Admin rejects with a reason. A2) Customer already VERIFIED: request rejected.
- **Business rules:** Limits are read from configuration per level.

#### US-03: View balance and history (FR-3, Must)
**As a** customer, **I want to** see my available balance, held balance and transaction history, **so that** I know how much I can spend and what happened to my money.

- **Preconditions:** Customer is logged in.
- **Postconditions:** None (read-only).
- **Acceptance criteria:**
  - Given 1,000 EGP available and a 352.50 EGP hold, when I open my wallet, then I see available 647.50 and held 352.50.
  - Given no transactions, when I open the history, then an empty list is returned (not an error).
- **Main flow:** 1) Customer requests the wallet. 2) System sums ledger entries. 3) System returns balances and a paginated, newest-first history.
- **Alternative flows:** A1) Expired token: 401. A2) Asking for another customer's wallet: 403.
- **Business rules:** Balances are computed from the ledger. Customers see only their own data.

#### US-04: Top up the wallet (FR-4, Must)
**As a** customer, **I want to** top up my wallet by simulated card or agent cash, **so that** I have money to pay bills.

- **Preconditions:** Customer is logged in and not blocked; for cash, an agent is logged in.
- **Postconditions:** A top-up ledger entry exists and the available balance increases; audit record written.
- **Acceptance criteria:**
  - Given a valid simulated card and amount 500.00, when I top up, then the balance increases by exactly 500.00 and a ledger entry exists.
  - Given the simulated card is declined, then the balance is unchanged and I see the reason.
- **Main flow:** 1) Customer chooses method and amount. 2) Simulated gateway authorises. 3) System adds a ledger credit. 4) System confirms the new balance.
- **Alternative flows:** A1) Card declined: no ledger entry. A2) Agent cash: agent wallet debited and customer wallet credited in one transaction. A3) Repeated request: idempotency key returns the first result.
- **Business rules:** Amount greater than 0 with 2 decimals. A top-up is atomic.

#### US-05: Ledger-based balances (FR-5, Must)
**As a** finance auditor, **I want** every balance change to create a ledger entry, **so that** balances can always be proven and reconstructed.

- **Preconditions:** A money event occurs (top-up, hold, charge, release, refund, fee, commission).
- **Postconditions:** An immutable ledger entry exists with type, amount, wallet, payment reference and timestamp.
- **Acceptance criteria:**
  - Given any money movement, when it completes, then at least one ledger entry exists.
  - Given a wallet, when I sum its entries, then the result equals the balance shown by the API.
  - Given an attempt to update or delete a ledger entry, then it is rejected.
- **Main flow:** 1) Operation starts a DB transaction. 2) It writes ledger entries. 3) It commits; the balance is derived.
- **Alternative flows:** A1) Transaction fails: nothing written. A2) Correction needed: a compensating entry is added, never an edit.
- **Business rules:** Ledger is append-only. Balance never below 0. Exact decimals only.

### Module 2: Biller Catalog

#### US-06: Manage billers and services (FR-6, Must)
**As an** admin, **I want to** add, edit and disable billers and services, **so that** the catalog stays current without code changes.

- **Preconditions:** User has the ADMIN role.
- **Postconditions:** Catalog updated; audit record written.
- **Acceptance criteria:**
  - Given valid biller data, when I add a biller, then it appears in the catalog as active.
  - Given an active biller, when I disable it, then customers cannot start new payments to it, and in-flight payments continue.
- **Main flow:** 1) Admin submits create or edit. 2) System validates. 3) System saves. 4) System logs the action.
- **Alternative flows:** A1) Duplicate biller code: rejected. A2) Non-admin: 403. A3) Min greater than max: validation error.
- **Business rules:** A biller defines min/max amounts and required input fields. Adding a biller needs only an adapter and configuration.

#### US-07: Browse billers and input fields (FR-7, Must)
**As a** customer, **I want to** see the available billers and what each needs from me, **so that** I know what to enter (for example a meter number).

- **Preconditions:** Customer is logged in.
- **Postconditions:** None (read-only).
- **Acceptance criteria:**
  - Given 4 billers where 1 is disabled, when I list billers, then only the 3 active ones are shown.
  - Given I select ElectroCo, then I see "meter number" as a required field.
- **Main flow:** 1) Customer opens the list. 2) System returns active billers grouped by service. 3) Customer selects one and sees its fields and min/max amounts.
- **Alternative flows:** A1) Empty catalog: empty list. A2) Unknown biller ID: 404.
- **Business rules:** Disabled billers are hidden from customers.

### Module 3: Payment Processing

#### US-08: Bill inquiry with fee and total (FR-8, Must)
**As a** customer, **I want to** run a bill inquiry and see the amount, fee and total, **so that** I know what I will pay before confirming.

- **Preconditions:** Customer logged in; biller active.
- **Postconditions:** No money moves. The system creates a short-lived quote containing an opaque quote ID, the biller service, customer input fingerprint, bill amount, fee, total and expiry.
- **Acceptance criteria:**
  - Given meter 12345 owes 350.00 and the fee is 2.50, when I run the inquiry, then I see amount 350.00, fee 2.50, total 352.50.
  - Given a quote has expired or its biller service or customer input does not match the later payment request, when I try to pay it, then the request is rejected and a new inquiry is required.
  - Given the biller is down, then I get a clear "biller unavailable" message.
- **Main flow:** 1) Customer enters biller and fields. 2) System calls the biller adapter. 3) System calculates the fee. 4) System shows amount, fee and total.
- **Alternative flows:** A1) Meter not found: "invalid account". A2) Biller timeout: inquiry fails with retry message. A3) NetCo has no live inquiry: customer enters the amount.
- **Business rules:** Fee comes from the fee rules (US-17). Inquiry never holds funds. A payment uses the server-stored quote snapshot; the client cannot supply or change the quoted amount, fee or total.

#### US-09: Pay a bill from the wallet (FR-9, FR-12, Must)
**As a** customer, **I want to** pay a bill from my wallet, **so that** I do not have to queue at the biller's office.

- **Preconditions:** A valid, unexpired inquiry quote exists; customer logged in and not blocked; wallet has at least the quoted total.
- **Postconditions:** On success the payment is Completed, the hold became a final charge, fee income is credited, customer notified.
- **Acceptance criteria:**
  - Given balance 1,000 and total 352.50, when ElectroCo confirms, then the payment is Completed, balance is 647.50, held is 0 and fee income is 2.50.
  - Given balance below the total, then the payment is Rejected with "insufficient funds" and the biller is never called.
  - Given the biller refuses, then the hold is released and the payment is Failed.
- **Main flow:** 1) Customer confirms the quote ID. 2) System loads and validates the stored quote snapshot. 3) Fraud checks pass. 4) System holds the quoted total. 5) System persists the payment intent and hold before sending the request with a unique reference. 6) Biller confirms. 7) Hold becomes a charge. 8) Fee is credited. 9) Notification sent.
- **Alternative flows:** A1) Fraud check fails: Rejected. A2) Insufficient funds: Rejected. A3) Biller refuses: Failed (US-14). A4) Biller timeout: Unknown (US-13).
- **Business rules:** Funds are held before the biller is called. The state, hold and a durable biller-submit job are committed before the outbound biller call; an open database transaction is never held while waiting for a biller. Two simultaneous payments on one wallet: one succeeds, the other is Rejected. Concurrency handled by row locking or optimistic versioning.

#### US-10: Idempotent payment requests (FR-10, Must)
**As a** customer on a slow network, **I want** a repeated request not to charge me twice, **so that** I am safe when my app retries.

- **Preconditions:** Request carries an idempotency key.
- **Postconditions:** Only one payment exists for that key.
- **Acceptance criteria:**
  - Given a payment created with key K, when the same request with key K arrives, then the first result is returned and no second charge occurs.
  - Given the same key with a different amount, then the request is rejected with 409 Conflict.
  - Given two matching requests with a new key arrive concurrently, then exactly one payment and one biller submission are created.
- **Main flow:** 1) Request arrives with key. 2) System looks it up. 3) New key: process and store. 4) Later duplicate returns the stored result.
- **Alternative flows:** A1) First request still processing: duplicate returns the current state. A2) Key missing: 400.
- **Business rules:** Key is unique per customer and payment endpoint (unique DB constraint). The stored record includes a canonical request fingerprint and original response; reuse with different biller, customer input, quote or amount returns 409 Conflict. Keys are kept at least 24 hours.

#### US-11: Enforce payment life cycle (FR-11, Must)
**As a** system owner, **I want** payments to follow only the allowed transitions, **so that** the state is always trustworthy.

- **Preconditions:** A payment exists.
- **Postconditions:** Payment is in exactly one valid state; each change is recorded in history.
- **Acceptance criteria:**
  - Given SentToBiller, when the biller confirms, then it moves to Completed.
  - Given Completed, when any transition is attempted, then it is refused and the state is unchanged.
  - Given Initiated, when a direct move to Completed is attempted, then it is refused.
- **Main flow:** 1) Event occurs. 2) State object checks whether the transition is allowed. 3) It applies it. 4) It stores a history entry.
- **Alternative flows:** A1) Illegal transition raises an error and is logged.
- **Business rules:** Allowed transitions as in section 3.1. Completed, Rejected and Refunded are final.

#### US-12: Reject payments outside limits (FR-18, Must)
**As a** compliance officer, **I want** payments over the limits rejected with a clear reason, **so that** limits are enforced.

- **Preconditions:** Customer logged in.
- **Postconditions:** Payment Rejected; no hold; biller not called.
- **Acceptance criteria:**
  - Given a payment of 4 EGP, then it is rejected with "below minimum (5 EGP)".
  - Given 10,001 EGP, then it is rejected with "above maximum (10,000 EGP)".
  - Given a BASIC customer who paid 4,900 EGP today, when they pay 200, then it is rejected with "daily limit exceeded".
- **Main flow:** 1) Request arrives. 2) Limit rules check amount and daily total. 3) A violation gives Rejected plus a reason code.
- **Alternative flows:** A1) VERIFIED customer gets the 30,000 EGP limit. A2) Daily total resets at midnight Africa/Cairo.
- **Business rules:** Single payment 5 to 10,000 EGP; daily 5,000 (BASIC) and 30,000 (VERIFIED); values from configuration.

#### US-13: Handle biller timeout as Unknown (FR-13, Must)
**As a** customer, **I want** a slow biller not to cost me money wrongly, **so that** I am charged only if the biller really received the payment.

- **Preconditions:** Payment is in SentToBiller.
- **Postconditions:** Payment is Unknown with funds held, or later Completed or Failed.
- **Acceptance criteria:**
  - Given ElectroCo replies after 12 s, when the 10 s timeout passes, then the payment is Unknown, money stays held and I see "being processed".
  - Given an Unknown payment, then it is re-queried after 1, 5 and 15 minutes.
  - Given an Unknown payment, then it is never refunded automatically.
- **Main flow:** 1) Timeout expires. 2) Payment moves to Unknown. 3) Customer is told. 4) Durable retry commands are scheduled. 5) A query result moves it to Completed or Failed.
- **Alternative flows:** A1) Retry confirms: Completed. A2) Retry says refused: Failed, hold released. A3) All 3 retries inconclusive: waits for reconciliation (US-26).
- **Business rules:** Timeout 10 s. Retries at 1, 5, 15 minutes. Each retry is idempotent and claimed once even when multiple workers are running. Funds are released only when the biller is certain not to have received the payment.

#### US-14: Failed payment releases the hold (FR-12, FR-30, Must)
**As a** customer, **I want** my money back when the biller refuses, **so that** I do not lose money for a failed payment.

- **Preconditions:** Payment is in SentToBiller or Unknown and the biller refuses.
- **Postconditions:** Payment is Refunded, hold released to available balance, SMS explains the reason.
- **Acceptance criteria:**
  - Given AquaCo refuses with an error code, then the payment becomes Failed, the hold is released and the payment becomes Refunded.
  - Given the failure, then I receive an SMS with a clear reason mapped from the biller code.
- **Main flow:** 1) Biller refuses. 2) Payment moves to Failed. 3) System releases the hold (ledger entry). 4) Payment moves to Refunded. 5) Notification sent.
- **Alternative flows:** A1) Release fails midway: rollback and retry. A2) SMS provider down: payment still Refunded (US-23).
- **Business rules:** Failed leads to Refunded only through a hold release. Biller error codes map to customer-friendly messages.

### Module 4: Biller Integration

#### US-15: Receive async TopUpNet callbacks (FR-14, Must)
**As the** system, **I want to** accept TopUpNet callbacks and ignore duplicates, **so that** each payment completes exactly once.

- **Preconditions:** A TopUpNet payment is in SentToBiller after an "accepted" reply.
- **Postconditions:** Payment is Completed or Failed; duplicates logged and ignored.
- **Acceptance criteria:**
  - Given a pending payment, when "success" arrives, then it is Completed.
  - Given an already Completed payment, when "success" arrives again, then nothing changes and the duplicate is logged.
  - Given an unknown reference, then the callback returns 404 and is logged.
- **Main flow:** 1) TopUpNet replies "accepted". 2) Minutes later it calls the callback URL. 3) System validates the reference. 4) System applies the transition.
- **Alternative flows:** A1) Callback says "failed": Failed, hold released. A2) Callback never arrives: re-query or reconciliation. A3) Malformed callback: 400.
- **Business rules:** Callbacks are idempotent by provider event ID and payment reference. Each callback carries an HMAC-SHA256 signature over its canonical payload and timestamp; signatures, a five-minute replay window and the event ID are verified before processing. Callback endpoints are authenticated.

#### US-16: Support multiple biller formats (FR-15, FR-32, Must)
**As a** developer, **I want** one adapter per biller hiding its protocol, **so that** the rest of the system sees one interface.

- **Preconditions:** Billers configured; mock servers running.
- **Postconditions:** ElectroCo (REST/JSON), AquaCo (SOAP-style XML) and TopUpNet (async) all work through one interface.
- **Acceptance criteria:**
  - Given a payment to each of the 3 billers, then each completes through the same `BillerGateway` interface.
  - Given AquaCo is down, then ElectroCo and TopUpNet payments continue normally.
  - Given a new biller is added, then only a new adapter and configuration are added.
- **Main flow:** 1) Payment Processing asks the factory for the adapter by biller code. 2) Adapter translates the request. 3) It calls the biller. 4) It translates the answer into a common result.
- **Alternative flows:** A1) Biller unreachable: timeout or circuit breaker gives Unknown or inquiry failure. A2) AquaCo rejects an amount above the bill: Failed with mapped code.
- **Business rules:** Timeout 10 s for live billers. NetCo batch is optional.

### Module 5: Fees and Commissions

#### US-17: Calculate fees (FR-16, Must)
**As the** finance manager, **I want** fees calculated by the defined rules, **so that** PayLink earns the correct income.

- **Preconditions:** A biller and an amount are given.
- **Postconditions:** A fee is returned and, after completion, recorded as fee income.
- **Acceptance criteria:**
  - Given electricity or water, then the fee is 2.50 EGP.
  - Given a mobile top-up of 50 EGP, then the fee is 1.00 (1.5% = 0.75, minimum 1); for 200 EGP it is 3.00.
  - Given internet 200 EGP, then the fee is 2.00; for 201 EGP it is 4.00.
  - Given an active promotion on ElectroCo, then its fee is 0.00; outside the dates it is 2.50.
- **Main flow:** 1) Fee module picks a strategy by biller type. 2) Checks the promotion window. 3) Returns the fee rounded half-up to 2 decimals.
- **Alternative flows:** A1) No fee rule for the biller: error, payment not allowed. A2) Promotion ended: normal fee.
- **Business rules:** Fixed 2.50; 1.5% min 1; tiered 2/4; promotion sets fee to 0 for one biller within dates; exact decimals.

#### US-18: Agent pays for a customer and earns commission (FR-17, Should)
**As an** agent, **I want to** pay a bill on a customer's behalf and earn a commission, **so that** I am paid for serving customers.

- **Preconditions:** Agent logged in with enough wallet balance.
- **Postconditions:** On completion, the agent wallet receives 40% of the fee.
- **Acceptance criteria:**
  - Given a fee of 2.50, when the payment completes, then 1.00 EGP is credited to the agent's wallet.
  - Given the payment fails, then no commission is paid.
  - Given a promotion with fee 0, then the commission is 0.00.
- **Main flow:** 1) Agent enters the customer's biller details. 2) Normal payment flow runs from the agent wallet. 3) On completion the commission is calculated. 4) Commission credited.
- **Alternative flows:** A1) Insufficient agent balance: Rejected. A2) Payment Unknown: commission waits until Completed.
- **Business rules:** Commission = 40% of the service fee (configurable); paid only on Completed.

### Module 6: Fraud Checks

#### US-19: Velocity rule (FR-19, FR-29, Should)
**As a** risk officer, **I want** accounts that make too many payments quickly to be blocked, **so that** fraud and bot attacks are limited.

- **Preconditions:** Customer starts a payment.
- **Postconditions:** If violated, the account is blocked for 10 minutes and the payment is Rejected.
- **Acceptance criteria:**
  - Given 5 payments in the last 60 s, when a 6th arrives, then it is Rejected and the account is blocked for 10 minutes.
  - Given the block has expired, then payments work again.
- **Main flow:** 1) Fraud chain runs the velocity rule. 2) Counts payments in the sliding 60 s window. 3) Over 5 triggers the block. 4) Audit log written.
- **Alternative flows:** A1) Count is 5 or fewer: chain continues. A2) Already blocked: rejected with "temporarily blocked".
- **Business rules:** More than 5 in 60 s gives a 10-minute block. Rejected attempts count (A2). Chain order: blocked account, velocity, daily limit.

#### US-20: Support blocks or unblocks an account (FR-21, FR-29, Should)
**As a** support employee, **I want to** block and unblock accounts, **so that** I can stop suspected fraud and restore genuine users.

- **Preconditions:** User has the SUPPORT role.
- **Postconditions:** Account status changes; audit record has who and why.
- **Acceptance criteria:**
  - Given an active account, when I block it with a reason, then new payments are Rejected as "account blocked".
  - Given a blocked account, when I unblock it, then payments work again.
- **Main flow:** 1) Support finds the account. 2) Chooses block or unblock and enters a reason. 3) System updates the status. 4) System logs the action.
- **Alternative flows:** A1) Empty reason: rejected. A2) Already in that state: "no change". A3) Customer tries: 403.
- **Business rules:** Reason is mandatory. Blocking does not cancel in-flight payments. Held funds stay safe.

### Module 7: Support and Notifications

#### US-21: Search a payment (FR-20, Must)
**As a** support employee, **I want to** search a payment by reference and see its full history, **so that** I can answer customer complaints.

- **Preconditions:** User has the SUPPORT role.
- **Postconditions:** None (read-only; access is logged).
- **Acceptance criteria:**
  - Given a valid reference, when I search, then I see the payment details and every state transition with timestamps and ledger entries.
  - Given an unknown reference, then I get "not found".
- **Main flow:** 1) Support enters the reference. 2) System returns the payment, state history, ledger entries and notification status.
- **Alternative flows:** A1) No match: empty result. A2) Customer role: 403.
- **Business rules:** Each payment has a unique reference. Phone numbers are partly masked for support.

#### US-22: Completion and failure notifications (FR-22, Must)
**As a** customer, **I want** an SMS and a push message when my payment completes or fails, **so that** I know the result immediately.

- **Preconditions:** A payment reached Completed or Failed.
- **Postconditions:** SMS and push are sent or queued with the status recorded.
- **Acceptance criteria:**
  - Given a Completed payment, then I receive an SMS and a push with amount, biller and reference.
  - Given a Failed payment, then the message includes the reason.
- **Main flow:** 1) Payment state changes. 2) Event published. 3) Notification module picks a template. 4) Sends SMS and push.
- **Alternative flows:** A1) SMS fails: see US-23. A2) No push token: only SMS sent.
- **Business rules:** A notification failure never changes the payment result. Templates are configurable.

#### US-23: Notification retry (FR-23, Should)
**As the** system, **I want to** retry failed notifications 3 times, **so that** temporary provider outages do not lose messages.

- **Preconditions:** A notification attempt failed.
- **Postconditions:** Notification is Delivered, or Undelivered after 3 failed retries.
- **Acceptance criteria:**
  - Given the SMS provider is down, when a payment completes, then the payment is still Completed and the SMS is retried 3 times.
  - Given all 3 retries fail, then the notification is marked Undelivered.
- **Main flow:** 1) Send fails. 2) Retry scheduled. 3) Retried up to 3 times. 4) Delivered or Undelivered recorded.
- **Alternative flows:** A1) A retry succeeds: Delivered, retrying stops.
- **Business rules:** Max 3 retries, then Undelivered. Undelivered messages are visible to support.

### Module 8: Admin, Audit and Reconciliation

#### US-24: Edit fees and limits without redeploying (FR-24, Should)
**As an** admin, **I want to** change fee and limit values at runtime, **so that** business changes do not need a release.

- **Preconditions:** User has the ADMIN role.
- **Postconditions:** New values apply to new payments; change audited with old and new value.
- **Acceptance criteria:**
  - Given the BASIC daily limit is 5,000, when I change it to 6,000, then the next payment uses 6,000 without a restart.
  - Given a negative fee, then the change is rejected.
- **Main flow:** 1) Admin submits the new value. 2) System validates. 3) Saves and refreshes the cache. 4) Logs the change.
- **Alternative flows:** A1) Invalid value: rejected. A2) Non-admin: 403.
- **Business rules:** In-flight payments keep the fee shown at inquiry. Business numbers are never hard-coded.

#### US-25: Audit log (FR-25, Must)
**As an** auditor, **I want** every money movement and admin action recorded with who, when and why, **so that** I can investigate any change.

- **Preconditions:** A money movement or admin action occurs.
- **Postconditions:** An audit record exists with actor, timestamp, action, reason and before/after values.
- **Acceptance criteria:**
  - Given any ledger entry, then a matching audit record exists (100%).
  - Given an admin disables a biller, then the record shows admin ID, time and reason.
  - Given an attempt to edit an audit record, then it is refused.
- **Main flow:** 1) Action executes. 2) Audit entry written in the same transaction. 3) Auditor queries by date, actor or payment.
- **Alternative flows:** A1) Audit write fails: the whole action rolls back.
- **Business rules:** Audit log is append-only. No sensitive data (passwords, full card numbers) is logged.

#### US-26: Daily reconciliation (FR-26, FR-31, Should)
**As a** finance officer, **I want** a nightly comparison with the biller's settlement file, **so that** differences are found and fixed.

- **Preconditions:** A settlement file has arrived.
- **Postconditions:** A reconciliation report is produced and Unknown payments are resolved.
- **Acceptance criteria:**
  - Given the file lists a payment PayLink marked Failed, then the report flags it for support review.
  - Given an Unknown payment appears in the file, then it becomes Completed.
  - Given an Unknown payment is explicitly marked not received or definitively refused in the file, then it becomes Failed and the hold is released.
  - Given an Unknown payment is simply absent from a file, then it remains Unknown and is flagged for support review.
  - Given a payment is in the file but missing in PayLink, then it is flagged.
- **Main flow:** 1) File loaded. 2) Each line matched by reference. 3) Differences classified. 4) Report generated.
- **Alternative flows:** A1) Malformed file: rejected, alert raised. A2) Missing file: alert raised, no auto-resolution.
- **Business rules:** Only an explicit definitive no-payment result may move an Unknown payment to Failed and release its hold. A missing or otherwise unmatched record is a mismatch: it is never refunded automatically and support reviews it. Amounts compared to the piaster.

#### US-27: Refund a completed payment (FR-27, Could)
**As a** customer, **I want to** request a refund of a completed payment, **so that** I can recover money after a mistake.

- **Preconditions:** Payment is Completed and owned by the customer.
- **Postconditions:** If approved, a compensating ledger entry returns the money; the original payment record is unchanged.
- **Acceptance criteria:**
  - Given a Completed payment, when I request a refund, then a request is created as Pending.
  - Given support approves, then the amount is credited back and I am notified.
  - Given support rejects, then the balance is unchanged and the reason is sent.
- **Main flow:** 1) Customer requests with a reason. 2) Support reviews. 3) Support approves. 4) System writes reversal entries and notifies.
- **Alternative flows:** A1) Rejected. A2) Duplicate request: rejected. A3) Biller refund unsupported: manual follow-up.
- **Business rules:** Refund after Completed is a separate reversal flow (A1), not a life-cycle change. Service-fee refund policy: see decision D-09.

#### US-28: Admin daily totals (FR-28, Could)
**As an** admin, **I want to** see daily totals of payments, fees, commissions and failures per biller, **so that** I can monitor the business.

- **Preconditions:** User has the ADMIN role.
- **Postconditions:** None (read-only).
- **Acceptance criteria:**
  - Given 10 Completed payments today, when I open the dashboard, then I see count, total amount, fees earned and commissions paid.
  - Given AquaCo had 3 failures, then failures per biller show AquaCo 3.
- **Main flow:** 1) Admin chooses a date. 2) System aggregates ledger and payment data. 3) Returns totals per biller.
- **Alternative flows:** A1) No data: zeros. A2) Future date: rejected.
- **Business rules:** Totals are derived from the ledger so they always match balances.

---

## 8. Ambiguities, questions and decisions

### 8.1 Ambiguities found in the brief

| ID | Ambiguity / question | Source | Decision | Rationale |
|---|---|---|---|---|
| D-01 | FR-27 allows refunding a Completed payment, but Completed is final and Refunded is reachable only from Failed | Brief 2.5 vs FR-27 | Refund after completion is a separate **reversal flow** with its own request entity and compensating ledger entries; the payment life cycle is unchanged | Keeps the state machine exactly as specified |
| D-02 | FR-2: how is a customer verified? | FR-2 | Customer submits a simulated ID; an **admin approves** | Simple, auditable, no external KYC |
| D-03 | FR-4: what is "simulated card" and "agent cash"? | FR-4 | A mock card gateway endpoint (fixed test card numbers approve or decline); agent cash moves money from the agent wallet to the customer wallet atomically | Testable without a real gateway |
| D-04 | FR-19: is the 60 s window fixed or sliding? Do rejected attempts count? | FR-19 | **Sliding** window; **all attempts count**, including rejected ones | Stricter and harder to game |
| D-05 | FR-24 vs "put numbers in configuration": file or database? | FR-24, 2.6 | Fees and limits are stored in the **database** with a cache refreshed on change | Changes at runtime without redeploying |
| D-06 | FR-17: whose wallet pays when an agent pays for a customer? | FR-17 | The **agent's wallet** is debited (the customer gives cash); commission is credited to the agent's wallet | Matches the real agent-terminal flow |
| D-07 | FR-15: is NetCo batch in scope? | FR-15 | **Out of scope** for the first release; the design leaves room for it (adapter + scheduled job) | Optional and the most work for the least marks |
| D-08 | Can more than one promotion run at once? What commission applies when fee = 0? | 2.6 | One promotion per biller at a time; commission is 40% of the actual fee, so **0 when fee = 0** | Follows the stated rule literally |
| D-09 | Does a customer refund (FR-27) include the service fee? | FR-27 | The service fee **is refunded only if the biller refunds**; otherwise only the bill amount is returned, decided by support | Avoids losing fee income on valid payments |
| D-10 | Does the daily limit count Rejected, Failed or Unknown payments? | FR-18 | Only **Completed, FundsHeld, SentToBiller and Unknown** payments count (money committed); Rejected, Failed and Refunded do not | Customers are not penalised for failures |
| D-11 | Which time zone defines "a day"? | FR-18 | **Africa/Cairo**, resetting at 00:00 | Local business day |
| D-12 | Which fee is charged if fee rules change between inquiry and payment? | FR-8, FR-24 | The **fee shown at inquiry** is stored and charged in a short-lived, server-side quote snapshot; a payment must reference that quote and cannot alter its biller, inputs, amount, fee or total | Customer sees what they pay and cannot tamper with the quoted total |
| D-13 | Is the "5 payments" rule per account or per device? | FR-19 | Per **account** | Brief says "from one account" |
| D-14 | Total mark inconsistency: Phase 2 shows 70 in one table and 60 in another | Brief 1 vs 4 | 60 (system) + 10 (individual discussion) = 70; no action needed | Clarified for the team |
| D-15 | Hold amount: bill only or bill + fee? | 2.2 | Hold the **total (amount + fee)** | The brief's example holds 352.50 |
| D-16 | Authentication method | Not specified | Token-based (JWT) with roles CUSTOMER, AGENT, SUPPORT, ADMIN | Standard and testable |
| D-17 | Currency and precision | 2.6 | EGP only; decimals with 2 places (biller v2 uses piasters, converted inside the adapter) | Isolates the ElectroCo v2 change |

### 8.2 Questions to ask the instructors (open)

1. Should the NetCo batch integration be implemented for full marks, or is it only a bonus?
2. For the ElectroCo v2 request signing, is HMAC-SHA256 with a shared secret acceptable in the mock?
3. Can the "simulated card" gateway be an internal module, or must it be a separate mock container?
4. Is a simple message broker (for example RabbitMQ or Redis streams) acceptable for the event-driven evolution?
5. Which language and framework are expected to be declared in Phase 1? Decided by the team:** Spring Boot (Java 25, Maven), PostgreSQL 17, Docker Compose. Fixed for Phase 2, as the brief requires.

### 8.3 AI-assisted questions and corrections

| Prompt | What the AI got wrong or asked | What we changed |
|---|---|---|
| Testing, initial prompt (2026-11-24) | Used `@SpringBootTest`, which starts the Spring context. That is an integration test, not the requested unit test. | Re-prompted to forbid `@SpringBootTest` and use reflection on `@SpringBootApplication`. Added as `PaylinkApplicationAnnotationTests`. |
| CI/CD, initial prompt (2026-11-24) | The workflow did not state the Java version, use the Maven Wrapper, run on pull requests, cache dependencies or build the Docker image. | Re-prompted with Java 25, `./mvnw -B verify`, push and pull_request triggers, Maven caching and a local Docker build. |
| Design, diagram source (2026-11-25) | The diagrams omit the server-stored quote snapshot (D-12, US-08), the durable biller-submit and retry job (US-09, US-13) and the 5 to 10,000 EGP amount check (FR-18) in the pay-bill sequence. The class diagram shows Payment to IdempotencyRecord as 0..1 while the ER diagram shows exactly 1. The use-case diagram has no admin approval of a verification upgrade (US-02, D-02). | Found in team review. Corrections to the diagrams are listed as open and will be made in a follow-up change. |

---

## 9. Traceability

| Requirement | Story | Hard case (brief 2.7) |
|---|---|---|
| FR-10 | US-10 | 1 |
| FR-13 | US-13 | 2 |
| FR-12, FR-30 | US-14 | 3 |
| FR-9, FR-5 | US-09, US-05 | 4 |
| FR-23 | US-23 | 5 |
| FR-14 | US-15 | 6 |
| FR-26 | US-26 | 7 |
| FR-15, FR-6 | US-16, US-06 | 8 |

---

## 10. Sign-off

| Role | Name | Date |
|---|---|---|
|| Product lead | Ahmed Tamer | 2026-11-26 |
| Quality and DevOps lead | Seif Mohamed | 2026-11-26 |
| Architecture lead | Nada Mostafa | 2026-11-26 |
