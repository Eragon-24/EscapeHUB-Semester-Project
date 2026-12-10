# EscapeHub — Standalone Distribution (Docker Compose)

Run EscapeHub on any machine **without** installing IntelliJ, Java/JDK, Maven, or a local PostgreSQL server.
Both the EscapeHub application and PostgreSQL run inside Docker containers on a shared Docker network.

## Prerequisites

- [Docker Engine](https://docs.docker.com/engine/install/) or [Docker Desktop](https://www.docker.com/products/docker-desktop/) with Docker Compose v2 (`docker compose version`).
- The files in this `distribution/` folder (`compose.yaml`, `.env.example`, `README.md`).

## Quick Start

1. **Create your `.env` file** from the template inside the `distribution/` directory:
   - On Windows (PowerShell):
     ```powershell
     Copy-Item .env.example .env
     ```
   - On macOS / Linux:
     ```bash
     cp .env.example .env
     ```

2. **Configure `.env`**:
   - Set `ESCAPEHUB_VERSION` to the published release tag you want to run (for example `v0.1.6`).
   - Change `POSTGRES_PASSWORD` to a strong password.
   - Optionally change `APP_PORT` if port `8080` is already in use on your machine.

3. **Pull the published images**:
   ```bash
   docker compose pull
   ```

4. **Start EscapeHub and PostgreSQL in the background**:
   ```bash
   docker compose up -d
   ```

5. **Check container status**:
   ```bash
   docker compose ps
   ```
   Confirm that `db` shows `(healthy)` and `app` shows `Up`.

6. **Inspect startup logs**:
   ```bash
   docker compose logs -f app
   ```
   Wait until the logs show that Flyway connected to `jdbc:postgresql://db:5432/escapehub`, applied schema migrations, and logged `Started EscapeHubApplication`. Press `Ctrl + C` to exit the log stream (containers keep running).

7. **Open the application in your browser**:
   - Application: `http://localhost:8080`
   - Health endpoint: `http://localhost:8080/actuator/health` (expected: `{"groups":["liveness","readiness"],"status":"UP"}`)

## Stopping and Restarting Containers

- **Restart containers (preserves all data):**
  ```bash
  docker compose restart
  ```
- **Stop and remove containers while preserving database data:**
  ```bash
  docker compose down
  ```
- **Stop containers and completely wipe database data (full reset):**
  ```bash
  docker compose down -v
  ```

## Database, Migrations, and Persistence

- **Spring profile:** The `app` container starts with `SPRING_PROFILES_ACTIVE=postgres` and connects to PostgreSQL over the internal Docker network (`jdbc:postgresql://db:5432/...`), not `localhost`.
- **Flyway migrations:** Schema migrations in `src/main/resources/db/migration` run automatically on startup when the `postgres` profile is active.
- **Mission definitions & seed data:** Mission definitions (rooms, stages, routes, puzzles) are bundled in the application configuration (`application.yml`), so no separate database seed script is required. User accounts, sessions, mission runs, progress, and journal evidence are stored in PostgreSQL.
- **Persistent volume:** Database data is stored in the named Docker volume `escapehub-postgres-data` and survives container restarts and `docker compose down`.

## Upgrading to a New Version

1. Update `ESCAPEHUB_VERSION` in `.env` to the new release tag (matching a Git tag such as `v0.1.7`).
2. Pull the new image and recreate the application container:
   ```bash
   docker compose pull
   docker compose up -d
   ```

## Published Image & Versioning

- Registry image: `ghcr.io/eragon-24/escapehub`
- Release tags follow lowercase semantic versioning Git tags (`vX.Y.Z`), built and pushed automatically by `.github/workflows/docker-publish.yml` only after all tests and Checkstyle checks pass.