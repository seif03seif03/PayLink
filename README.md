# PayLink

PayLink is a Java 25 Spring Boot backend for utility-bill payments from a digital wallet. This repository currently contains the Phase 1 application scaffold, Docker setup, CI workflow, and initial tests.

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
