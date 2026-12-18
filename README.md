# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet. It includes payment processing, fees, fraud checks, notifications, the biller catalog, provider adapters, callbacks, and reconciliation. See the [module contracts](docs/phase2-contracts.md) for integration details.

**Integration status** — Accounts, Wallet, Ledger, Audit, and the account-based payment flow are integrated. Migrations through V428 are included. See [financial hard-case verification](docs/financial-hard-cases.md) for coverage and its limits.

## Prerequisites

- Java 25 for Maven verification
- Docker Desktop with Docker Compose for the integrated stack

## Run with Docker after integration

From the repository root:

```bash
docker compose up --build
```

After startup, check the application health endpoint:

```text
http://localhost:8080/actuator/health
```

Stop the stack with:

```bash
docker compose down
```

To also remove the local PostgreSQL data volume, run `docker compose down -v`.

## Build, lint, and test locally

The Maven build runs Checkstyle, compiles the project, runs the tests and generates a JaCoCo coverage report. Verification requires at least 70% combined line coverage across the `domain` and `application` packages, including fee strategies.

```bash
./mvnw -B clean verify
```

On Windows PowerShell, use:

```powershell
.\mvnw.cmd -B clean verify
```

Open `target/site/jacoco/index.html` for the full report. To run the payment flow tests alone, use `./mvnw -B -Dtest=PaymentFlowIntegrationTests test`.

## API documentation

With the application running, open [Swagger UI](http://localhost:8080/swagger-ui/index.html).
The generated OpenAPI documents are available as [JSON](http://localhost:8080/v3/api-docs)
and [YAML](http://localhost:8080/v3/api-docs.yaml). The specification is generated from the
registered API controllers; the test suite checks that their routes are represented.

Use **Authorize** in Swagger UI with a valid JWT for protected routes. A JWT must contain an
account UUID as its subject and a `roles` claim; admin routes require `ADMIN`, support account
routes require `SUPPORT`, and payment operations enforce their documented role and ownership
rules. Set `PAYLINK_SECURITY_JWT_SECRET` to the configured signing secret (at least 32 UTF-8
bytes) before using bearer tokens. The application validates JWTs; this API does not issue them.
Wallet top-ups and payment creation require an `Idempotency-Key` header.

TopUpNet callbacks use `X-TopUpNet-Signature`, a hexadecimal HMAC-SHA256 value rather than a JWT.
The signed UTF-8 message is `eventId`, `paymentReference`, uppercase status, amount with two
decimal places, and timestamp in epoch milliseconds, joined by newline characters. Configure
`TOPUPNET_CALLBACK_SECRET`; the callback timestamp must be within five minutes of server time.

## Continuous integration

The [CI workflow](.github/workflows/ci.yml) runs on every push and pull request. It uses Temurin Java 25, runs `./mvnw -B verify`, reports line coverage in the job summary and builds the Docker image without publishing it.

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

The card top-up endpoint uses a simulated gateway: `SIMULATED_APPROVED` is an approved
test payment token. Card top-ups and agent cash transfers require an `Idempotency-Key`
header. Never send real card details to the simulator.

The project targets Java 25. When validating locally with Java 21, the compiler
override used for this branch is:

```powershell
.\mvnw.cmd '-Dmaven.compiler.release=21' -B clean verify
```

This override is only a local compatibility check; Java 25 remains required
for the supported build and CI.
