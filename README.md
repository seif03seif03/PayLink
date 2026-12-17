# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet. This Phase 2 branch implements fees, inquiry quotes, fraud checks, payment limits, payment execution and notifications. See the [module contracts](docs/phase2-contracts.md) for responsibilities and retry behavior.

**Branch status** — The complete V401–V416 migration chain is included. Run Maven verification below to exercise these modules with H2 and test adapters. A standalone application startup still requires implementations of the Account, Wallet, Catalog and Biller Gateway ports. The public payment API is pending.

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

## Continuous integration

The [CI workflow](.github/workflows/ci.yml) runs on every push and pull request. It uses Temurin Java 25, runs `./mvnw -B verify`, reports line coverage in the job summary and builds the Docker image without publishing it.

Open the repository's **Actions** tab in GitHub to see the workflow status and logs.
