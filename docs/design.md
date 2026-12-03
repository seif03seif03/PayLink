# PayLink Design Pack (Phase 1)

**Project:** PayLink bill-payment and wallet backend  
**Source of truth:** [requirements.md](requirements.md), especially sections 3–9.  
**Diagram format:** Mermaid source files (`.mmd`), kept in Git so they can be reviewed and edited. The diagrams are design artifacts; they do not imply that the corresponding application code or database schema has already been implemented.

## Diagrams

| Design artifact | Editable source |
|---|---|
| Use-case diagram | [design/use-case-diagram.mmd](design/use-case-diagram.mmd) |
| Domain class diagram | [design/domain-class-diagram.mmd](design/domain-class-diagram.mmd) |
| Pay-bill sequence | [design/sequence-pay-bill.mmd](design/sequence-pay-bill.mmd) |
| Failed-payment refund sequence | [design/sequence-refund-failed-payment.mmd](design/sequence-refund-failed-payment.mmd) |
| Payment state diagram | [design/payment-state-diagram.mmd](design/payment-state-diagram.mmd) |
| Database ER diagram | [design/database-er-diagram.mmd](design/database-er-diagram.mmd) |

Each file contains only its diagram source. Preview Mermaid in GitHub Markdown or paste the source into Mermaid Live Editor. Review changes against the requirement IDs shown in the source and the rules below.

## Modeling notes and decisions

- A payment's state transitions match requirements section 3.1 exactly. `Failed` becomes `Refunded` after the held funds are released. `Unknown` keeps its hold until a biller response or reconciliation resolves it. `Completed`, `Rejected`, and `Refunded` are terminal.
- A failed-payment refund is the automatic release of a payment hold after a definitive failure (FR-12, FR-30). A customer refund request for an already `Completed` payment (FR-27) is a separate, optional reversal request and is not a payment-state transition (D-01).
- The payment sequence includes the 10-second live-biller timeout, the retry schedule at 1, 5, and 15 minutes, TopUpNet's asynchronous callback, and idempotent request handling. Fee and total shown at inquiry are retained for payment (D-12); the hold is for bill amount plus fee (D-15).
- The class diagram distinguishes business entities from external biller adapters. The adapter interface isolates REST/JSON ElectroCo, SOAP-style XML AquaCo, and asynchronous TopUpNet protocols (FR-15, FR-32).
- In the ER model, immutable signed ledger entries are the source for available and held balances. A hold is tracked for lifecycle operations and is reflected in ledger entries; it is not a direct balance overwrite (FR-5). EGP values use exact decimal columns; no floating-point money is modeled (NFR-8, D-17).
- The ER diagram is a proposed logical schema that meets the brief's relational database direction. It is not a migration or a claim that these tables already exist in the code.
- The use-case diagram follows Lab 5 Prompt 3: `flowchart LR`, actors as stadiums (`C([Customer])`), use cases as `UC1` boxes inside subgraph `PayLink`, associations as `C --- UC1`, and extra behaviour as `UC4 -.->|"«extend»"| UC3`. Admin approval of a verification upgrade extends the customer request (US-02, D-02).

## Requirement coverage

The use cases cover the main actors and functions in FR-1–FR-28 plus team additions FR-29–FR-32. The sequences focus on the required payment and failed-payment release flows. The state and ER diagrams focus on lifecycle integrity, money records, idempotency, callbacks, notifications, audit, and reconciliation. The optional completed-payment reversal is represented separately from the state machine.

## Open design questions

The requirements pack still lists instructor questions about NetCo batch scope, ElectroCo v2 request signing, whether the simulated card gateway needs a separate container, broker choice, and the team framework decision. These diagrams use only the current documented team decisions; confirm those questions before final implementation where they affect architecture.
