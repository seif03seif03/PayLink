# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet. The `feature/ahmed-phase2` branch adds the biller catalog, provider adapters, callback/job infrastructure, and settlement reconciliation. See [Phase 2 progress](docs/phase2-progress.md) for implementation status and integration dependencies.

## Prerequisites

- Docker Desktop with Docker Compose
- Java 25 (only needed when running Maven directly)

## Run with Docker

From the repository root:

```bash
docker compose up --build
```

After startup, check the application health endpoint:

```text
http://localhost:8080/actuator/health
```

## JavaFX desktop preview

The station-blue customer screen can also run as a standalone JavaFX preview. It uses clearly
marked demo data and does not submit payments to the backend:

```powershell
.\mvnw.cmd javafx:run
```

The preview lets you select a bill service, validate a sample subscriber number, inspect a demo
quote, and confirm a simulated payment. The API still requires an authenticated customer token
for real payment requests.

Stop the stack with:

```bash
docker compose down
```

To also remove the local PostgreSQL data volume, run `docker compose down -v`.

## Build, lint, and test locally

The Maven `verify` phase runs Checkstyle before compiling and executing tests.

```bash
./mvnw -B verify
```

On Windows PowerShell, use:

```powershell
.\mvnw.cmd -B verify
```

## Continuous integration

The [CI workflow](.github/workflows/ci.yml) runs on every push and pull request. It uses Temurin Java 25, runs `./mvnw -B verify`, and builds the Docker image without publishing it.

Open the repository's **Actions** tab in GitHub to see the workflow status and logs.

## Phase 2 configuration

The Docker Compose app reads configuration from environment variables:

| Variable | Purpose |
|---|---|
| `POSTGRES_PASSWORD` | PostgreSQL password; the Compose fallback is for local development only |
| `PAYLINK_SECURITY_JWT_SECRET` | Secret used to verify JWTs and authorize admin routes |
| `ELECTROCO_BASE_URL`, `ELECTROCO_API_TOKEN` | ElectroCo endpoint and bearer token |
| `ELECTROCO_PROTOCOL` | `v1` or `v2`; v2 also requires `ELECTROCO_SIGNING_SECRET` |
| `AQUACO_BASE_URL`, `AQUACO_API_TOKEN` | AquaCo endpoint and bearer token |
| `TOPUPNET_BASE_URL`, `TOPUPNET_API_TOKEN` | TopUpNet endpoint and bearer token |
| `TOPUPNET_CALLBACK_SECRET` | HMAC secret for TopUpNet callbacks |
| `RECONCILIATION_SCHEDULE_ENABLED` | Opt in to nightly settlement-file processing |
| `RECONCILIATION_DIRECTORY` | Directory containing `<BILLER>-<YYYY-MM-DD>.csv` files |
| `BILLER_JOBS_ENABLED` | Opt in to durable submit/re-query jobs |

Both scheduled integrations default to disabled. Payment Processing now
provides the `PaymentResolutionPort` used by callbacks, durable biller jobs,
and reconciliation. Configure PostgreSQL, provider credentials, and the
settlement directory before enabling either scheduler. Settlement CSV files
use the header `payment_reference,biller_reference,amount,status`, with status
values `SETTLED`, `REFUSED`, or `NOT_RECEIVED`.

The simulated card top-up endpoint returns `501 Not Implemented` until a real
payment-provider integration is available. Agent cash transfers require an
`Idempotency-Key` header.

The project targets Java 25. When validating locally with Java 21, the compiler
override used for this branch is:

```powershell
.\mvnw.cmd '-Dmaven.compiler.release=21' -B clean verify
```

This override is only a local compatibility check; Java 25 remains required
for the supported build and CI.
