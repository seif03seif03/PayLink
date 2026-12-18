# ADR 001: Modular monolith with durable event delivery

**Status:** Accepted for the current delivery; 2026-12-18.

## Context
Wallet, payment, catalog, biller, notification and reconciliation behavior must
run together locally, with financial updates protected by database transactions.

## Options
1. **Modular monolith:** one Spring application, module packages, PostgreSQL and
   explicit ports. Transactions and local debugging are straightforward; all
   modules share a process and compete for resources.
2. **Independent microservices:** separately deploy modules over a network. They
   can scale and fail independently, but require distributed consistency,
   versioned contracts, operational infrastructure and more difficult debugging.

## Decision and consequences
Keep the modular monolith and add a durable event bus in PostgreSQL to decouple
notification and reconciliation consumption from payment settlement. This is an
event-driven evolution, not an independently deployed service split. The app and
database remain single points of failure in local Compose. Revisit service
separation when measured load or independent deployment needs justify it.
