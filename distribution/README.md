# EscapeHub  EStandalone Distribution (Docker Compose)

Run EscapeHub on any machine **without** installing IntelliJ, Java/JDK, Maven, or a local PostgreSQL server.
Both the EscapeHub application and PostgreSQL run inside Docker containers on a shared Docker network.

## Prerequisites

- [Docker Engine](https://docs.docker.com/engine/install/) or [Docker Desktop](https://www.docker.com/products/docker-desktop/) with Docker Compose v2 (`docker compose version`).
- The files in this `distribution/` folder (`compose.yaml`, `.env.example`, `README.md`).

## Quick Start

1. **Create your `.env` file** from the template:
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