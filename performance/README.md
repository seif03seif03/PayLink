# Payment performance benchmark

This benchmark uses a disposable Compose project, PostgreSQL 17, PayLink, a local HTTP ElectroCo mock, and k6 1.4.2. It offers 100 payment-creation requests/s for 30 seconds of warm-up and 60 seconds of measurement. It reports accepted HTTP requests separately from payments settled by the asynchronous worker.

Read [the 18 December baseline report](reports/2026-12-18/report.md), [follow-up report](reports/2026-12-18/follow-up.md), and [correctness and balance-query follow-up](reports/2026-12-18/correctness-and-balance-query.md) for results and limitations. The baseline used a schema-validation override; the follow-ups fix the PostgreSQL mappings and run with normal validation enabled.

## Prerequisites

Java 25, Maven dependencies, Docker Desktop, Docker Compose, and the `grafana/k6:1.4.2`, `postgres:17-alpine`, `eclipse-temurin:25-jdk`, and `eclipse-temurin:25-jre` images are required. The stack defines resource limits in [compose.yml](compose.yml). The workload generates synthetic accounts, quotes, and ledger balances; never run its seed script against a shared or production database.

## Run from the repository root in PowerShell

1. Build and start a **fresh disposable** stack. The command `down --volumes` below targets only the explicitly named `codex-paylink-perf` Compose project and deletes its synthetic database.

```powershell
docker compose -p codex-paylink-perf -f performance/compose.yml down --volumes
.\mvnw.cmd -B -DskipTests package
docker compose -p codex-paylink-perf -f performance/compose.yml up -d --build
docker compose -p codex-paylink-perf -f performance/compose.yml logs app
```

Wait for the log line `Started PaylinkApplication` and check `docker compose -p codex-paylink-perf -f performance/compose.yml ps` before seeding. Flyway must finish before the next step.

2. Seed the empty benchmark database and create an output directory:

```powershell
Get-Content -Raw performance/seed.sql | docker compose -p codex-paylink-perf -f performance/compose.yml exec -T db psql -U paylink -d paylink -v ON_ERROR_STOP=1
New-Item -ItemType Directory -Force performance/results | Out-Null
```

3. Optional smoke test. Its fixture range is outside the main run's range:

```powershell
docker run --rm --network codex-paylink-perf_default --cpus=2 --memory=512m -e RATE=1 -e WARMUP_SECONDS=1 -e MEASURE_SECONDS=1 -e BASE_OFFSET=10500 -v "${PWD}\performance:/work" -w /work grafana/k6:1.4.2 run --summary-export /work/results/smoke.json /work/load.js
```

Check that the smoke requests returned `FUNDS_HELD` and subsequently reached `COMPLETED`. The smoke threshold can fail on a cold JVM and does not establish the performance target.

4. Run the benchmark and analyze the results:

```powershell
docker run --rm --network codex-paylink-perf_default --cpus=2 --memory=512m -v "${PWD}\performance:/work" -w /work grafana/k6:1.4.2 run --summary-export /work/results/run-summary.json --out json=/work/results/run-metrics.json /work/load.js
python performance/analyze.py performance/results/run-metrics.json
$measurementStart = ([datetimeoffset]((Get-Content -Raw performance/results/window-summary.json | ConvertFrom-Json).measured_start_utc)).ToUniversalTime().ToString('o')
Get-Content -Raw performance/completions.sql | docker compose -p codex-paylink-perf -f performance/compose.yml exec -T db psql -U paylink -d paylink -v ON_ERROR_STOP=1 -v "start=$measurementStart" > performance/results/completions.csv
```

k6 returns a nonzero exit code if a threshold fails; retain and report the failure. The window analyzer expects the default 60-second measurement. Completion counts are read from persisted `COMPLETED` state transitions; `completions.sql` assumes the default account range and 60-second duration. `run-summary.json` includes in-flight requests that complete in k6's grace period; `window-summary.json` includes only response points recorded within the measured minute. Raw output may be large and remains under the ignored results directory.

5. Record elapsed time, resource limits, versions, throughput, dropped requests, latency, final settlement counts, and any configuration overrides. Then remove only the benchmark stack and its synthetic data:

```powershell
docker compose -p codex-paylink-perf -f performance/compose.yml down --volumes
```

The opt-in `Server-Timing` instrumentation wraps the local payment response and records the time from servlet-filter entry through generation of that response. It does not measure time queued before the filter or asynchronous biller settlement; buffering and formatting add some overhead. It is disabled by default outside this benchmark.
