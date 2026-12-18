# Payment performance report — 18 December 2026

## Outcome

The tested configuration **did not meet either performance target**. This is one local baseline, not a capacity limit for all deployments.

| Requirement | Target | Result | Assessment |
| --- | --- | --- | --- |
| NFR-2 completed payment throughput | At least 100 payments/s sustained for 60 seconds after a 30-second warm-up | 138 payments completed during the measured minute across both warm-up and measured cohorts: **2.30/s average**. The 60 one-second completion buckets ranged from 0 to 10. No measured-cohort payment completed within that minute. | **Not met** |
| NFR-3 PayLink-owned payment response | 95% under 300 ms | **7,555.5 ms p95** for 3,382 measured payment responses completed within the minute. Including requests that finished during the post-test grace period, k6 reported 7,477.2 ms p95 for the measured scenario. | **Not met** |

The full measured scenario successfully returned `FUNDS_HELD` for 3,631 requests, including 249 responses after the one-minute window. Within the minute, 3,382 requests returned successfully (**56.37 accepted requests/s**); accepted requests are not completed payments. k6 dropped 2,370 scheduled measured iterations because no VU was free. Those requests were never sent and must not be counted as successful or as HTTP errors. There were zero recorded HTTP/payment-response errors among the requests that were sent. The measured scenario recorded 6,001 scheduled iterations including a boundary iteration.

After the load stopped, all 3,631 accepted measured payments eventually reached `COMPLETED`; their first completion was at 04:30:15.887660 UTC and their last at 04:31:58.300004 UTC. Their ledger contained 7,262 HOLD entries (two movements per hold) and 3,631 CAPTURE entries. One payment across the run entered `UNKNOWN` and subsequently completed. The database had no remaining payment backlog when the final totals were captured.

## Environment and workload

- **Code:** `develop` commit `9610067f94b2c0ee00841a7666fb1722cf39c212`, with the opt-in request-timing filter in this change. Java 25.0.5.1 and PostgreSQL 17.12.
- **Docker Desktop:** Linux engine with 12 logical CPUs and approximately 15.5 GiB available. The Windows host reported 12 logical CPUs and approximately 31.8 GiB RAM.
- **Container limits:** PayLink 4 CPUs / 2 GiB, PostgreSQL 2 CPUs / 1 GiB, mock biller 1 CPU / 256 MiB, k6 2 CPUs / 512 MiB. The application used a 20-connection Hikari pool and a maximum 1,400 MiB Java heap.
- **Load generator:** `grafana/k6:1.4.2`; constant arrival rate of 100 iterations/s, 30-second warm-up and 60-second measured scenario, up to 300 VUs per scenario with up to 30 seconds for in-flight requests to finish. The two scenarios can overlap while warm-up requests drain.
- **Time:** measured window started 2026-12-18 04:28:48.990490 UTC (06:28:48.990490 Cairo) and lasted 60 seconds.
- **Path:** actual `POST /api/payments`, authenticated with synthetic customer JWTs, with real fraud, daily-limit, wallet hold, ledger, audit, asynchronous payment execution, and a local HTTP ElectroCo mock. Notifications used the existing mock providers.
- **Fixtures:** 15,000 synthetic accounts, pre-funded wallets and pre-created unexpired quotes with distinct users and idempotency keys. Each payment used a 10 EGP bill plus 1 EGP fee. Direct fixture funding is test setup, not production transaction evidence. Inquiry throughput is not included. This run uses ElectroCo only; a mixed-biller workload was not measured.
- **Smoke check:** before the run, four low-rate requests completed through the same app, ledger, and mock biller.

## Timing boundary and interpretation

When `PAYLINK_PERFORMANCE_TIMING_ENABLED=true`, a high-priority servlet filter records `System.nanoTime` from filter entry until the payment response is ready and emits `Server-Timing: paylink;dur=...`. It includes application security and local processing through the `FUNDS_HELD` response, but excludes time queued before servlet-filter entry and the asynchronous biller settlement after the response. Response buffering and header generation add measurement overhead. The measured client-side p95 for the same in-window scenario was **10,089.4 ms**, including network and client-side wait.

The application could not start with its default Hibernate schema validation against the Flyway PostgreSQL schema: `ledger_entry.currency` was found as PostgreSQL `CHAR` while Hibernate expected a `VARCHAR` JDBC type. The disposable benchmark stack therefore set `SPRING_JPA_HIBERNATE_DDL_AUTO=none`; Flyway migrations still ran. This is a separate startup defect and means this measurement does not establish that the default deployment starts correctly.

CPU samples during load showed PayLink around 394–408% CPU against its 4-CPU limit, PostgreSQL around 155–202% against 2 CPUs, and mock biller approximately 0–4% against 1 CPU. These snapshots indicate saturation in the app/database portion but do not establish a root cause. JVM profiling, connection-pool and database wait metrics, and controlled follow-up tests are needed before choosing an optimization.

## Data and reproducibility

- [Window summary](window-summary.json), [k6 summary](run-summary.json), [accepted responses by second](per-second.csv), and [settled payments by second](completions.csv) contain aggregated synthetic-test results.
- [Benchmark instructions](../../README.md) document the isolated stack, workload, fixture and analysis commands. Full raw k6 output is generated locally under ignored `performance/results/`; it is not committed.
- The same workload must be rerun after fixes on a fresh disposable database. Do not infer that larger resource limits or another environment would meet the targets without measuring them.

The workload uses k6's [constant-arrival-rate executor](https://grafana.com/docs/k6/latest/using-k6/scenarios/executors/constant-arrival-rate/). See the k6 documentation for the meaning of [dropped iterations](https://grafana.com/docs/k6/latest/using-k6/scenarios/concepts/dropped-iterations/).
