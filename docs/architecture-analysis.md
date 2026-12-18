# Architecture quality analysis

**Scope:** modular monolith, PostgreSQL and the durable payment event bus in
Compose. This analysis describes trade-offs; it is not a benchmark or an SLA.

## Performance
In-process ports and one database avoid network hops for payment validation and
financial updates. The event bus adds two inserts per terminal outcome and polling
queries; consumers process one item per poll per subscriber, so the current
default is not intended to sustain high throughput. PostgreSQL indexes pending
deliveries and `SKIP LOCKED` permits multiple workers to claim different rows.
Database contention, polling delay, synchronous external provider calls and event
backlog are risks. Measure payment throughput, queue age and p95 latency under
representative load before claiming any performance requirement is met.

## Availability
Payment settlement and event insertion share a transaction: rollback leaves no
event, while a committed event survives application restart. Each subscriber has
its own acknowledgement; a failure rolls back its delivery and later polling
retries it. Notification records are deduplicated and reconciliation inserts are
idempotent. Delivery can occur more than once across a crash, so provider-side
idempotency is still necessary. PostgreSQL and the single Compose app instance
remain single points of failure. A poison event can delay a subscriber because
there is no dead-letter queue; monitor logs and pending delivery age.

## Modifiability
Ports isolate many module contracts, provider adapters absorb biller protocol
differences, and subscriber delivery records let the two consumers evolve
independently. PostgreSQL table ownership is logical rather than enforced; the
documented direct SQL boundary exceptions can make changes propagate. Adding a
new subscriber currently requires application code and database deployment, and
the shared event schema must be versioned carefully. A broker or separate services
could improve independent scaling and deployment, at the cost of operational
complexity, a transactional outbox relay and distributed failure handling.
