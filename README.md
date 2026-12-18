# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet.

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

The [CI workflow](.github/workflows/ci.yml) runs on every push and pull request. It uses Temurin Java 25, runs `./mvnw -B verify` with a disposable PostgreSQL service for the financial hard cases, tests the mocks, uploads the JaCoCo report, and builds the Docker image. The pipeline reports domain-package line coverage and fails unless it is above 70%. The local report is at `target/site/jacoco/index.html`; run `python scripts/check-domain-coverage.py` after Maven verification to check the same threshold locally.

Open the repository's **Actions** tab in GitHub to see the workflow status and logs.

## Deployment and rollback

Successful CI on a push to `main` triggers deployment to a dedicated Linux GitHub Actions self-hosted runner labelled `paylink-deploy`, using the `production` environment. Configure that runner and environment in GitHub before enabling deployment. The runner host needs Docker with the Compose plugin, `curl`, and permission to use Docker; port 8080 on its loopback interface must be available. Configure any public access separately through a reverse proxy. Only trusted maintainers should administer this runner and the production environment: runner jobs have access to the host's Docker daemon.

The deployment job builds `paylink:<commit-sha>` on the runner, replaces the application container, and polls `/actuator/health` for `UP` for up to 150 seconds. A failed health check fails the job and prints container logs; it does not automatically restore the previous version. Images remain on the host until removed, so retain the previous working image when cleaning up. This deployment currently runs the application scaffold only; provision persistent services and application configuration separately when they are needed.

To roll back, identify the last healthy commit SHA from the Actions history and run the following on the deployment host from a checkout containing `docker-compose.deploy.yml` and `scripts/deploy.sh`:

```bash
docker image inspect paylink:<previous-commit-sha>
PAYLINK_IMAGE=paylink:<previous-commit-sha> bash scripts/deploy.sh
```

The script performs the same health check and returns a nonzero status if the rollback is unhealthy. If the image is missing, rebuild it from that commit before retrying. Investigate any failed health check with `docker compose -p paylink-production -f docker-compose.deploy.yml logs app`. Coordinate rollback with deployments: a later successful push to `main` will deploy again. Database migrations and data restoration are not included in this procedure and must be planned when persistence is introduced.
