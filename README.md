# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet.

## Prerequisites

- Docker Desktop with Docker Compose
- Java 25 (only needed when running Maven directly)

## Run with Docker

From the repository root:

```bash
docker compose up --build -d
docker compose ps -a
```

Wait until the app and database are healthy and `demo-data` has exited with code
0. The first build can take several minutes while dependencies are downloaded.

After startup, check the application health endpoint:

```text
http://localhost:8080/actuator/health
```

Compose starts PostgreSQL and local ElectroCo, AquaCo and TopUpNet mock billers.
Once the app is healthy, the `demo-data` container adds one demo service and fee
per biller and basic payment limits. It is safe to rerun; existing data is retained.
The mocks and default credentials are for local development only. Payment outcomes
in the mocks are kept in memory and reset when the mock containers restart.

Compose enables a PostgreSQL-backed payment event bus. Terminal payment outcomes
are written with the settlement transaction and consumed independently by
Notifications and Reconciliation. Administrators can inspect the event-fed
settlement worklist at `GET /api/admin/reconciliation/events/{billerCode}`.
See [architecture analysis](docs/architecture-analysis.md) and the
[architecture decisions](docs/adr/) for retry and availability trade-offs.

The API specification is available at `http://localhost:8080/v3/api-docs` (JSON)
and `http://localhost:8080/v3/api-docs.yaml`, with interactive documentation at
`http://localhost:8080/swagger-ui/index.html`. Protected operations require a JWT;
the local signing secret defaults to `paylink-local-jwt-secret-at-least-32-bytes`.
For local testing, register a customer through `POST /api/accounts` and run
`python scripts/demo-token.py <accountId>` to generate a one-hour CUSTOMER token.
Enter that token in Swagger UI using **Authorize**. The local token utility is
for demonstration only and requires Python 3 on the host.
To check the full local payment flow, run `python scripts/smoke-demo.py`; it
creates a customer, tops up the wallet and pays each of the three demo billers.
ElectroCo defaults to v1; set `ELECTROCO_PROTOCOL=v2` before starting Compose to
exercise its signed v2 protocol. Provider URLs and development secrets can be
overridden through the environment variables shown in `docker-compose.yml`.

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

The [CI workflow](.github/workflows/ci.yml) runs on every push and pull request. It uses Temurin Java 25, runs `./mvnw -B verify` with a disposable PostgreSQL service for the financial hard cases, tests the mocks, uploads the JaCoCo report, validates the deployment configuration, and builds versioned application, mock-biller and seed images. The pipeline reports domain-package line coverage and fails unless it is above 70%. The local report is at `target/site/jacoco/index.html`; run `python scripts/check-domain-coverage.py` after Maven verification to check the same threshold locally.

Open the repository's **Actions** tab in GitHub to see the workflow status and logs.

The [deployment comparison](docs/deployment-comparison.md),
[final report](docs/final-report.md) and [prompt log](docs/prompt-log.md) are in
the repository. Page-limited PDF copies of the comparison and report are in
[`output/pdf/`](output/pdf/).

## Deployment and rollback

Successful CI on a push to `main` runs the deployment job on a GitHub Actions
self-hosted runner labelled `paylink-deploy`, using the `production` environment.
The team must register and keep that runner online and configure the environment
in the repository. Any environment approval rules can delay deployment. The host
needs Docker with Compose v2 (including `up --wait`), Bash, `curl` and Docker
daemon access; on Windows, install Git for Windows and use Docker Desktop's Linux
containers. The release binds port 8080 to loopback by default; set the runner's
`PAYLINK_DEPLOY_PORT` environment variable to use another port. Runner jobs can
control Docker, so restrict administration of the runner to trusted maintainers.

The job builds `paylink:<commit-sha>`, `paylink-mock:<commit-sha>` and
`paylink-seed:<commit-sha>` on the runner and runs [deploy.sh](scripts/deploy.sh).
It starts PostgreSQL, the app and three mocks, waits for their health checks,
then loads demo data and checks `/actuator/health`. PostgreSQL data persists in
the `paylink-local-deploy_pgdata` Compose volume. The development secrets and mock
providers are for a team-local demonstration; configure the environment before
using the stack for anything else. A failed health check fails the job; rollback
is manual. Retain all three images for the last healthy release.

To roll back, identify the last healthy commit SHA from the Actions history and
use the deployment host checkout of that release, including its matching
`docker-compose.deploy.yml` and `scripts/deploy.sh`. Substitute the **same** SHA
in all three image tags:

```bash
export PAYLINK_IMAGE=paylink:<previous-commit-sha>
export PAYLINK_MOCK_IMAGE=paylink-mock:<previous-commit-sha>
export PAYLINK_SEED_IMAGE=paylink-seed:<previous-commit-sha>
bash scripts/deploy.sh
```

The script checks that all three images exist and runs the same health and seed
checks. If an image is missing, rebuild it from the matching commit first.
Investigate failures with `docker compose -p paylink-local-deploy -f
docker-compose.deploy.yml logs`. Coordinate rollback with the runner because a
later successful push to `main` deploys again. **Image rollback does not reverse
Flyway migrations or restore data.** Confirm the older release supports the current
schema; if it does not, use a verified database backup and a separately planned
restore. Do not remove the database volume as part of an image rollback.
