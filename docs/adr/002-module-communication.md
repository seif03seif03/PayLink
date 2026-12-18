# ADR 002: Ports and durable payment outcome events

**Status:** Accepted for the current delivery; 2026-12-18.

## Context
Payment coordinates synchronous validation and financial work and must notify
downstream modules after a definitive outcome without treating a timeout as failure.

## Options
1. **Direct service calls:** simple and immediate, but callers become coupled to
   implementation and downstream outages can lengthen the payment path.
2. **Ports for synchronous calls plus a durable event bus:** typed contracts
   preserve boundaries; independently acknowledged event deliveries allow retry.
   This introduces eventual consistency, duplicate handling and queue monitoring.
3. **External message broker:** provides independent broker operations and richer
   routing, but adds infrastructure, a transactional-outbox relay and deployment
   complexity. It remains an option if database polling becomes a bottleneck.

## Decision and consequences
Use shared immutable `contracts` ports for synchronous work and a PostgreSQL
transactional event bus for terminal payment outcomes. Settlement and delivery
rows commit together. Notification and reconciliation have separate delivery
records; consumers use idempotent storage. Delivery is at least once, not exactly
once, and notification provider calls must tolerate retries. Generic account
notifications and settlement-file scheduling remain in-process.
