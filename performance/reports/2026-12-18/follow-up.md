# Payment performance investigation — 18 December 2026

## Outcome

The PostgreSQL schema validation defect is fixed, and a confirmed shared-wallet lock bottleneck has been removed. **Neither performance requirement was met** in the final local run. The response time below ends at the `FUNDS_HELD` response; settlement completes asynchronously.

| Measurement | Baseline | Final follow-up | Requirement |
| --- | ---: | ---: | --- |
| Completed payments during the 60-second window, including the warm-up cohort | 138 (2.30/s average) | 500 (8.33/s average; 0–27 in individual seconds) | At least 100/s sustained: not met |
| PayLink response p95, responses recorded during the window | 7,555.5 ms | 4,029.5 ms | Under 300 ms: not met |
| Successful responses recorded within the window | 3,382 | 5,737 | Acceptance is not settlement |
| Scheduled measured iterations dropped by k6 | 2,370 | 224 | Dropped requests were not sent |

In the final run, 5,776 measured requests returned successfully by the end of the grace period and none produced recorded response errors. Zero measured-cohort payments completed during the measured minute; its 500 completed payments were from earlier requests. The final client-observed HTTP p95 for responses within the window was 5,039.1 ms. Requests arriving after all available k6 VUs were occupied were dropped, so these results do not establish capacity at the full offered rate.

All 5,776 accepted measured-cohort payments eventually reached `COMPLETED`, between 12:40:52.030085 and 12:41:55.044127 UTC. At the final database check, all 8,211 executions across the smoke, warm-up and measured cohorts were complete; no `UNKNOWN` or `FAILED` history transitions were recorded.

The baseline, lock-only, experimental batching, and final runs each used the same 100/s offered load, 30-second warm-up, 60-second measurement, container CPU and memory limits, fixtures, local biller mock, and timing boundaries described in the [baseline report](report.md). Results are individual local runs and include normal run-to-run variability. The baseline disabled Hibernate schema validation; all follow-up runs used normal validation. The final measured window began at 2026-12-18 12:39:35.170855 UTC.

## Investigation and changes

1. Flyway creates `ledger_entry.currency` and `ledger_posting_operation.fingerprint` as fixed-width `CHAR`, while Hibernate expected `VARCHAR`. Explicit JDBC `CHAR` mappings fix both startup failures. The disposable benchmark no longer disables validation. An environment-gated PostgreSQL integration test starts the application against the migrated schema with validation enabled.
2. During the diagnostic load, PostgreSQL showed nine transactions waiting for the shared `BILLER_CLEARING` wallet row while another held its lock. Settlement credits that system wallet and the revenue wallet; it does not debit them. Capture now retains the payer and applicable agent-wallet locks but does not lock those credit-only system wallets. A real-PostgreSQL concurrency test failed before the change and passed afterward, checking that independent captures reach the ledger concurrently and that their held balances and credit entries are correct.
3. PostgreSQL statement statistics showed 5,177 ledger-entry lookups alongside 5,174 ledger-entry inserts in a short diagnostic profile. The assigned IDs made Spring Data's save path check whether new entities already existed. Known-new ledger operations, ledger entries, and idempotency records now use `EntityManager.persist` followed by a flush; existing transactions, database constraints, and idempotency checks remain. These changes eliminate the respective merge existence checks. The instrumented profile was diagnostic and is not directly comparable to the benchmark runs.
4. An additional trial enabled global Hibernate JDBC batching. It produced 167 completions in the minute, 5,298.4 ms server p95, and 1,433 dropped iterations. The global batching setting was removed; individual runs cannot isolate whether batching or ordinary variability caused the difference. The final measurement reflects the code without that setting.

The lock-only run, before the new-insert persistence change, recorded 193 completions in the minute, 4,202.2 ms server p95, 5,427 successful in-window responses, and 326 dropped iterations. These results identify a real lock and improved observed results, but they do not prove that the remaining bottleneck is solved. The load also saturates application/database resources under the configured limits; investigate worker scheduling, database connection contention, transaction duration and remaining SQL using repeatable profiles before further tuning.

## Evidence and limitations

- Final aggregated data: [window](follow-up-window.json), [k6 summary](follow-up-summary.json), [responses per second](follow-up-seconds.csv), and [settlements per second](follow-up-completions.csv).
- [Lock-only window](lock-only-window.json), [summary](lock-only-summary.json), [responses](lock-only-seconds.csv), and [settlements](lock-only-completions.csv); [batching experiment window](batching-window.json), [summary](batching-summary.json), [responses](batching-seconds.csv), and [settlements](batching-completions.csv).
- The local benchmark uses synthetic accounts and one mock biller, not production data or external biller latency. The server timing excludes queueing before the filter and subsequent settlement; client latency is reported separately. One run per configuration is insufficient for statistical confidence.
- PowerShell can automatically convert the JSON timestamp to local time. The [run instructions](../../README.md) explicitly convert it back to UTC before querying settlement history.
- Maven `verify` passed 322 tests, including the PostgreSQL validation and concurrent-capture tests, and met the configured coverage checks. A separate focused persistence and financial regression run passed 38 tests.
