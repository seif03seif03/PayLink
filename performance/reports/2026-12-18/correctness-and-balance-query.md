# Correctness and balance-query follow-up — 18 December 2026

This follow-up uses the 9610067 develop baseline plus the fixes in this worktree: PostgreSQL CHAR mappings, the previously investigated credit-only system-wallet lock and assigned-ID insert changes, internal ledger conservation validation, and additional financial regression tests. The second run also combines the available and held wallet balance queries. The tests and measurements ran before these worktree changes were committed, so do not treat the base hash alone as the complete tested code.

## Results

Both runs used the documented benchmark's fresh synthetic PostgreSQL database, resource limits, ElectroCo mock, 30-second warm-up and 60-second measured 100/s offered load. PostgreSQL schema validation was enabled. Each result is a single local run; differences cannot be attributed confidently to one change.

| Measurement | Before combined balance query | After combined balance query | Target |
| --- | ---: | ---: | --- |
| Completed in measured minute, all cohorts | 222 (3.70/s average; 0–20/s) | 497 (8.28/s average; 0–27/s) | 100/s sustained: not met |
| Measured-cohort completions in minute | 0 | 0 | Reported separately from warm-up completions |
| Accepted responses in minute | 4,759 | 5,594 | Acceptance is not settlement |
| Successful measured responses by grace end | 4,840 | 5,635 | — |
| Server response p95 in minute | 5,888.6 ms | 4,201.4 ms | Below 300 ms: not met |
| Client HTTP p95 in minute | 7,572.7 ms | 5,282.6 ms | Separate client boundary |
| Dropped scheduled iterations | 1,161 | 366 | Zero: not met |
| Recorded measured-response errors | 0 | 0 | Zero unexpected failures |

The first measured window started 13:00:38.176565 UTC; the second started 13:06:47.805289 UTC. The first run's 7,091 executions from all cohorts eventually reached COMPLETED. At one sample during that run PayLink used 381% of its four-CPU allocation and PostgreSQL used 199% of its two-CPU allocation. A single sample does not identify the dominant cause of latency.

In the second run all 5,635 accepted measured-cohort payments eventually reached COMPLETED, between 13:08:02.362189 and 13:08:58.523105 UTC. All 7,873 executions across the smoke, warm-up and measured cohorts were complete at the final check. Two payments entered UNKNOWN temporarily and subsequently completed; no FAILED transitions were recorded.

The new balance query computes both buckets in one SQL statement and database snapshot; the existing checks still reject a negative available or held balance. The pre- and post-change timings are observational, not proof of a causal improvement. These runs do not include queue-to-biller time in server response p95 and do not prove capacity under mixed billers or production-like historical data. See the [baseline](report.md) and [previous follow-up](follow-up.md) for details and earlier results.

## Verification and remaining risks

Maven `verify` passed 327 tests and coverage checks against an isolated PostgreSQL instance, including schema validation and tests for duplicate initiation, concurrent spending, independent concurrent captures, UNKNOWN outcomes and notification failure. The added tests reject unbalanced internal movements and incomplete internal reversals, verify both balance buckets, exercise an interrupted submission claim, and check rollback when a catalog service is disabled after inquiry.

Internal conservation does not validate external top-up authorization or prove that every caller and future operation preserves wallet balances. Provider duplicate-prevention guarantees and UNKNOWN escalation still require provider-specific evidence. A catalog exception currently rolls back the attempt and quote consumption; the desired fraud-history treatment remains a product decision. The system-wallet lock change must receive review across future debit, reversal and reconciliation paths before being relied upon as a general rule.

## Aggregated data

- Before balance query: [window](correctness-window.json), [k6 summary](correctness-summary.json), [responses](correctness-seconds.csv), [settlements](correctness-completions.csv).
- After balance query: [window](balance-query-window.json), [k6 summary](balance-query-summary.json), [responses](balance-query-seconds.csv), [settlements](balance-query-completions.csv).
- Raw k6 data and test logs remain in the ignored local results directory. The benchmark instructions are in [performance/README.md](../../README.md).
