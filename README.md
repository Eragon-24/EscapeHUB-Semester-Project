# EscapeHub

**Collaborative mystery missions platform with open data.**

EscapeHub is a web application (Spring Boot + Thymeleaf) in which registered players create a game session, share a join code and solve the puzzles of an escape-room mission together in real time. Progress is authoritative on the server and is broadcast to all participants.

## What EscapeHub does today

- **Accounts and login:** registration (`/register`) and form login (`/login`); passwords are stored hashed (BCrypt).
- **Multiplayer sessions:** an authenticated player creates a session (six-character join code); others join with the code. Only participants can see or change a session.
- **Mission runs:** a session has at most one active mission run. A run can be saved and resumed, and every run keeps its own game state, inventory, puzzles and evidence.
- **Configurable missions:** missions are defined in `application.yml` (`escapehub.missions.definitions`) and validated at startup. Two missions exist: `laboratory` and `sealed-archive` (see [US-043](docs/gameplay/US-043-SECOND-MISSION.md)).
- **Gameplay:** rooms and room changes, collectable items and inventory, item use on interaction points, text-answer and ordered-action puzzles, branch routes with discoveries (US-036), a shared exit-unlock rule, and a shared evidence journal.
- **Mission completion:** a mission is completed through `POST /game-sessions/{id}/mission/complete` once its requirements are met; the duration is recorded and further gameplay changes are rejected (`409`).
- **Real time:** updates are pushed to participants over Server-Sent Events.
- **Open data:** puzzle facts can come from Wikidata and Open Library, fetched server-side with timeouts/retries and stored as stable snapshots per mission run ([US-032](docs/integrations/US-032-WIKIDATA.md), [US-034](docs/integrations/US-034-EXTERNAL-API-RELIABILITY.md), [US-035](docs/integrations/US-035-EXTERNAL-DATA-SNAPSHOTS.md)).

Not part of the product: a public team-management UI/API (the `team` module contains domain code only) and mission selection through the API (a new run uses the configured default mission).

## Technology

Java 25, Spring Boot 4.1.2, Maven (wrapper included), Thymeleaf/HTML/CSS/JavaScript, Spring Security, Spring Data JPA/JDBC, Flyway, PostgreSQL 18 (H2 in-memory for local development), JUnit/Mockito/Spring Boot Test, Checkstyle, PIT (optional mutation testing), GitHub Actions, Docker / Docker Compose.

## Ways to run EscapeHub

| Goal | Use | Needs |
|---|---|---|
| Just try the released application | **[Docker Compose distribution](distribution/README.md)** (published image from GHCR) | Docker only |
| Develop with the fastest start | IntelliJ, `local` profile (in-memory H2) | JDK 25 |
| Develop against PostgreSQL | IntelliJ, `postgres` profile + `docker compose up -d db` | JDK 25, Docker |

### Run with Docker Compose (no JDK, Maven or IntelliJ needed)

The complete, up-to-date runbook (configure `.env`, `docker compose pull`, `up -d`, `ps`, `logs`, stop/reset, upgrade) is in **[distribution/README.md](distribution/README.md)**. In short:

```bash
cd distribution
cp .env.example .env        # PowerShell: Copy-Item .env.example .env
# edit .env: set ESCAPEHUB_VERSION (for example v0.1.7) and a strong POSTGRES_PASSWORD
docker compose pull
docker compose up -d
```

Then open <http://localhost:8080> (health: <http://localhost:8080/actuator/health>).

### Run in IntelliJ IDEA (local profile, no database needed)

1. Install a JDK 25 distribution and clone this repository to a normal local folder.
2. In IntelliJ choose **File → Open**, select the folder containing `pom.xml` and **Open as Project**; let Maven load the dependencies.
3. In **File → Project Structure → Project** set the SDK and language level to 25.
4. Run `src/main/java/com/escapehub/EscapeHubApplication.java`.
5. Open <http://localhost:8080>, register an account at `/register`, log in and create a session.

The default `local` profile keeps all data in memory (lost on restart) and binds to `0.0.0.0:8080` so the room can be opened on a trusted local network; do not configure router port forwarding.

### Run in IntelliJ with PostgreSQL (persistent data)

1. Copy `.env.example` to `.env` and replace the placeholder password with your own local value.
2. Start only the database container (the root `compose.yaml` defines just `db`):

   ```bash
   docker compose up -d db
   ```

3. In IntelliJ open **Run → Edit Configurations**, select `EscapeHubApplication` and add these environment variables (use the password from your `.env`):

   ```text
   SPRING_PROFILES_ACTIVE=postgres
   DB_URL=jdbc:postgresql://localhost:5432/escapehub
   DB_USERNAME=escapehub
   DB_PASSWORD=<your-local-password>
   ```

   IntelliJ does not import `.env` automatically, so set the variables in the Run Configuration. Flyway applies the migrations on startup (`ddl-auto: validate`).
4. Run the application.

Stop the database with `docker compose down`; add `-v` to also delete its volume (destructive).

## Using the application

1. Register at `/register`, then log in at `/login`.
2. Create a session (`POST /game-sessions`, button in the UI) and share the join code, or join with a code (`POST /game-sessions/join`).
3. The session creator starts a mission run; participants enter the room (`/multiplayer-room?session=<joinCode>`), inspect and collect items, solve puzzles, make route discoveries and keep evidence in the journal.
4. When the requirements are met the mission is completed and its duration is shown.

The full list of endpoints is in the **[API reference](docs/api/API-REFERENCE.md)**.

## Documentation

- [API reference](docs/api/API-REFERENCE.md) – endpoints, methods, authentication/authorization, responses
- [Changelog](CHANGELOG.md) – versions and important changes
- [Docker Compose distribution](distribution/README.md) – run without IntelliJ
- [Release verification checklist](docs/release/RELEASE-VERIFICATION.md) – tagging and clean-deployment check (US-058)
- [Architecture](docs/architecture/ARCHITECTURE.md) and [database model](docs/architecture/DATABASE_MODEL_DRAFT.md)
- [ADR template](docs/decisions/ADR-TEMPLATE.md)
- Gameplay: [US-043 second mission](docs/gameplay/US-043-SECOND-MISSION.md), [US-044 MVP requirements audit](docs/gameplay/US-044-MVP-GAMEPLAY-REQUIREMENTS-AUDIT.md), [Room 1 UI skeleton](docs/gameplay/ROOM-1-UI-SKELETON.md), [Room 3 UI skeleton](docs/gameplay/ROOM-3-UI-SKELETON.md)
- Integrations: [US-032 Wikidata](docs/integrations/US-032-WIKIDATA.md), [US-033 correlated archive](docs/integrations/US-033-CORRELATED-ARCHIVE.md), [US-034 reliability](docs/integrations/US-034-EXTERNAL-API-RELIABILITY.md), [US-035 snapshots](docs/integrations/US-035-EXTERNAL-DATA-SNAPSHOTS.md)
- Testing: [US-045 critical scenarios](docs/testing/US-045-CRITICAL-SCENARIOS.md), [US-046 mutation testing](docs/testing/US-046-MUTATION-TESTING.md)
- Process: [Definition of Done](docs/process/DEFINITION_OF_DONE.md), [AI usage log](docs/process/AI-USAGE-LOG.md)
- Architecture decisions: [ADR-001 configurable missions](docs/decisions/ADR-001-CONFIGURATION-BASED-MISSIONS.md), [ADR-002 external data snapshots](docs/decisions/ADR-002-EXTERNAL-DATA-SNAPSHOTS.md)
- [Contribution workflow](CONTRIBUTING.md)

## Configuring missions and rooms

Missions, rooms, puzzles and routes are data-driven under `escapehub.missions.definitions`, `escapehub.puzzles` and `escapehub.game-items.rooms` in `src/main/resources/application.yml`; the application refuses to start on an invalid definition. A new mission therefore needs configuration, not new gameplay code.

Branch routes of the `laboratory` mission (US-036): every route can be started at any time; its second discovery needs progress made elsewhere, and the final objective needs the last discovery of all three routes.

| Route | First discovery (always open) | Second discovery | Needs |
|---|---|---|---|
| `archive` | `archive-logbook` | `archive-drawer` | `archive-logbook`, `chemistry-residue` |
| `chemistry` | `chemistry-residue` | `chemistry-formula` | `chemistry-residue`, `archive-logbook` |
| `power` | `power-fuse-box` | `power-security-log` | `power-fuse-box`, solved `chest` puzzle |

Discoveries are stored per mission run; only the server records them (the generic shared-state endpoint refuses `progress.*` keys, a locked discovery answers `409`, non-participants get `403`).

## Project structure

```text
src/main/java/com/escapehub/
  config/       security and shared application configuration
  home/         landing page and health endpoint
  user/         registration, login, accounts
  team/         team domain code (no web layer yet)
  mission/      mission catalogue and definitions
  gameplay/     sessions, mission runs, rooms, inventory, shared state
  puzzle/       puzzle rules and validation
  evidence/     evidence journal
  progress/     mission, route and puzzle progress
  integration/  external API clients, reliability and snapshots
  common/       shared technical concerns
src/main/resources/
  application*.yml   configuration and mission definitions
  db/migration/      Flyway migrations (V1–V11)
  templates/, static/ Thymeleaf views and assets
distribution/        standalone Docker Compose distribution
docs/                architecture, API, gameplay, integration, testing docs
```

Feature modules are organized into `web`, `application`, `domain` and `infrastructure` packages.

## Build and tests

```bash
./mvnw test      # PowerShell: .\mvnw.cmd test
./mvnw verify    # tests + Checkstyle
```

Tests that need PostgreSQL run only when `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` are set. Automated tests use stubs and fixtures, never live public APIs.

Mutation testing is optional and not part of the default build:

```bash
./mvnw -Pmutation-testing test-compile org.pitest:pitest-maven:mutationCoverage
```

The report is written to `target/pit-reports/`; see the [US-046 report](docs/testing/US-046-MUTATION-TESTING.md).

## CI and releases

`.github/workflows/ci.yml` builds, tests and runs Checkstyle. `.github/workflows/docker-publish.yml` verifies the Docker build and the Compose stack on pull requests and publishes `ghcr.io/eragon-24/escapehub` for each `vX.Y.Z` tag. See the [changelog](CHANGELOG.md) for released versions.

## Security notes

- All pages and APIs except the public ones listed in the [API reference](docs/api/API-REFERENCE.md#authentication-and-authorization) require a logged-in user; session data is only available to the participants of that session.
- CSRF protection is enabled for form and `POST`/`PUT`/`DELETE` requests.
- The application has not had a production security review; run it on trusted networks.
- Never commit API keys, passwords or `.env` files. `.env.example` files contain placeholders only; set your own strong database password.
- Database changes are new Flyway migrations in `src/main/resources/db/migration`; never edit an applied migration.
