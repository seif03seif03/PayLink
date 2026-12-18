# ADR 003: Module-owned data in a shared database

**Status:** Accepted with existing boundary exceptions; 2026-12-18.

## Options
1. **Shared tables with unrestricted access:** simple SQL joins but changes to one
   schema can break unrelated modules, and ownership is ambiguous.
2. **Logical module ownership in one PostgreSQL database:** modules own their
   tables and expose ports or events. Local transactions stay simple, while
   boundary enforcement is conventional rather than enforced by deployment.
3. **Database per service:** strong isolation and independent schema changes,
   at the cost of distributed transactions and operational overhead.

## Decision and ownership
Choose logical ownership. Account owns account and verification records; Wallet
and Ledger own balances and postings; Catalog owns billers, services and input
fields; Fees owns pricing and limits; Payment owns quotes and execution;
Notifications owns notification and attempt records; Reconciliation owns
settlement batches, lines and its payment-event projection. The event bus owns
delivery rows. PostgreSQL and Flyway are shared infrastructure.

This is a target boundary, not a claim of perfect isolation: for example,
`PaymentBillerGatewayAdapter` currently queries payment-owned tables directly.
The reconciliation service uses the payment resolution port as authoritative
evidence; the asynchronous projection is an audit/worklist view and may lag.
