# EscapeHub

**Collaborative mystery missions platform with open data.**

This repository contains the IntelliJ-ready project for the Software Engineering semester project.

> Current status: V0.1.0 (US-001–US-006) is preserved as the first playable release. This branch also includes game sessions, shared progress, and the US-024 shared exit-unlock flow.

## Proposed stack

- Java 25 LTS
- Spring Boot 4.1.2
- IntelliJ IDEA
- Maven
- Thymeleaf, HTML, CSS and JavaScript
- PostgreSQL (target database)
- Spring Data JPA / Hibernate
- Flyway
- JUnit, Mockito and Spring Boot Test
- Checkstyle
- GitHub Actions
- Docker / Docker Compose

These are the current project proposals. Confirm the final choices with the team and instructor before treating them as approved decisions.

## Open in IntelliJ IDEA

1. Install a JDK 25 distribution.
2. Extract/clone this repository to a normal local folder.
3. In IntelliJ IDEA choose **File → Open** and select the folder containing `pom.xml` (or open `pom.xml`).
4. When IntelliJ asks, choose **Open as Project** and allow Maven to load dependencies.
5. Open **File → Project Structure → Project** and set Project SDK to JDK 25 and language level to 25.
6. Open `src/main/java/com/escapehub/EscapeHubApplication.java` and run `EscapeHubApplication`.
7. Visit `http://localhost:8080`.

The default `local` profile uses an in-memory H2 database and does not require Docker/PostgreSQL for the initial skeleton.

## Browser room and shared gameplay state

The branch provides a browser-based room view and the first game-session creation use case:

- `GET /multiplayer-room`: browser room layout for **US-014**.
- `POST /game-sessions`: creates a session for the authenticated user and displays its six-character join code (**US-011**).
- The **US-024** exit unlock is based on server-validated puzzle completion, collected items, and required route findings in the session's shared game state.
- `PostgresGameRepository` (profile `postgres`) persists the game state, including solved puzzles, collected items and the exit state (migration `V4`). The default `local` profile keeps it in memory.
- Active mission runs can be explicitly saved and resumed with `POST /game-sessions/{sessionId}/mission-runs/save`
  and `POST /game-sessions/{sessionId}/mission-runs/resume`. The snapshot contains room, inventory, puzzles,
  choices/unlocked routes and evidence; the `postgres` profile restores it from durable storage after restart.
- With the default `local` profile all data is in memory and is lost when the server restarts.
- The existing `GET /room` page and its V0.1 notebook interaction remain available; it links to the new room view.

Session participants share one authoritative game state. Puzzle answers are validated by the server, and the laboratory exit unlocks after the chest/key and power control-panel puzzles are complete and the team has made the `archive-drawer` and `power-security-log` discoveries on the `archive` and `power` routes. The exit state is included in session snapshots and broadcast to connected participants over Server-Sent Events. Clients cannot write puzzle progress, route discoveries or the exit-unlocked state through the generic shared-state endpoint.

Room item IDs and their UI display names are configured under `escapehub.game-items.rooms` in `application.yml`, grouped by room ID. Add another room as a sibling of `abandoned-laboratory` and list each item ID with its display name.

With the default `local` profile gameplay state is in memory and is cleared when the server restarts; with the `postgres` profile it persists across restarts. The room layout can be opened over a trusted local network when the local profile binds to `0.0.0.0:8080`; do not configure router port forwarding.

Session creation requires an authenticated principal. The UI exposes the create-session action after the authentication work (US-007/US-008) is integrated.

## Run with PostgreSQL

1. Copy `.env.example` to `.env` and change the local database password.
2. Start the database:

   ```bash
   docker compose up -d db
   ```

3. In IntelliJ open **Run → Edit Configurations**, select `EscapeHubApplication` and add these environment variables (replace the password with the value used in `.env`):

   ```text
   SPRING_PROFILES_ACTIVE=postgres
   DB_URL=jdbc:postgresql://localhost:5432/escapehub
   DB_USERNAME=escapehub
   DB_PASSWORD=your-local-password
   ```

   Note: Docker Compose reads `.env` automatically; IntelliJ does not automatically import that file unless a separate plugin is configured. For this skeleton, set the variables in the Run Configuration as shown.
4. Run the application from IntelliJ.

To stop the database:

```bash
docker compose down
```

To delete the local database volume as well (destructive):

```bash
docker compose down -v
```

## Branch routes (US-036)

The laboratory mission configures three routes. Every route can be started at any time; its second discovery needs progress made elsewhere, and the final objective needs the last discovery of all three. Routes, discoveries, their requirements, and objective discovery IDs live under `escapehub.missions.definitions[].route-map` in `application.yml`. New missions can define their own route maps there without changes to the gameplay code.

| Route | First discovery (always open) | Second discovery | Needs |
|---|---|---|---|
| `archive` | `archive-logbook` | `archive-drawer` | `archive-logbook`, `chemistry-residue` |
| `chemistry` | `chemistry-residue` | `chemistry-formula` | `chemistry-residue`, `archive-logbook` |
| `power` | `power-fuse-box` | `power-security-log` | `power-fuse-box`, solved `chest` puzzle |

- Discoveries are stored in the game of the active mission run (`progress.routes.*` attributes), so a new run starts empty and earlier runs keep theirs. No new database migration is needed.
- Puzzle route IDs and stage discovery requirements are validated against that mission's configured route map; the chest is associated with `archive`, not a separate `cabinet` route.
- Only the server records them: the generic shared-state endpoint refuses `progress.*` keys, a locked discovery is answered with `409` and changes nothing, and non-participants get `403`.
- The finding of a discovery is sent to the players only after it is made.
- The exit requires `archive-drawer` and `power-security-log`, which belong to different routes; the separate US-036 final objective still requires its configured discoveries from all three routes.

## Initial endpoints

- Landing page: `GET /`
- Original V0.1 room: `GET /room`
- Browser room view: `GET /multiplayer-room`
- Create game session: `POST /game-sessions`
- Submit a puzzle answer: `POST /game-sessions/{sessionId}/puzzles/{puzzleId}/answer`
- Subscribe to shared session updates: `GET /game-sessions/{sessionId}/events`
- Branch routes of the active mission run (US-036): `GET /game-sessions/{sessionId}/routes`
- Make a discovery on a route: `POST /game-sessions/{sessionId}/routes/{routeId}/discoveries/{discoveryId}`
- Basic API check: `GET /api/v1/health`
- Spring Boot health: `GET /actuator/health`

## Project structure

```text
src/main/java/com/escapehub/
  config/       shared application configuration
  home/         initial landing page and health endpoint
  user/         accounts and authentication
  team/         teams and memberships
  mission/      mission catalogue and definitions
  gameplay/     game sessions, room views and gameplay use cases
  puzzle/       puzzle rules and validation
  evidence/     evidence definitions and collected evidence
  progress/     mission, route and puzzle progress
  integration/  external API clients and snapshots
  common/       shared technical concerns
```

Feature modules are organized into `web`, `application`, `domain` and `infrastructure` packages (or focused integration subpackages).

## Build and tests

Run the Maven Wrapper from the repository root:

```powershell
.\mvnw.cmd test
.\mvnw.cmd verify
```

The verification lifecycle runs tests and Checkstyle. The Checkstyle engine is explicitly pinned to a Java 25-compatible release.

Mutation testing is scoped to the puzzle, gameplay, mission-catalog and evidence packages. Run it with:

```powershell
.\mvnw.cmd -Pmutation-testing test-compile org.pitest:pitest-maven:mutationCoverage
```

The HTML report is written under `target/pit-reports/`. See the [US-046 mutation testing report](docs/testing/US-046-MUTATION-TESTING.md) for scope and results. On Windows, PIT's forked test process may fail to load classes when the checkout path contains non-ASCII characters; the report records the workaround used here. Mutation testing is intentionally not part of the default build.

## Important implementation notes

- The security configuration is intentionally permissive in the initial scaffold. It is not production-ready. Implement and test authentication and authorization before adding real user operations.
- Database changes are added as new Flyway migrations in `src/main/resources/db/migration`; never edit a migration that has already been applied.
- Do not put API keys, passwords or `.env` files in Git.
- Keep mission definitions data-driven so another small mission can be added without copying core domain logic.
- Automated tests must use mocks/stubs/fixtures rather than depending on live public APIs.

## Documentation

- [Initial architecture](docs/architecture/ARCHITECTURE.md)
- [Database model draft](docs/architecture/DATABASE_MODEL_DRAFT.md)
- [ADR template](docs/decisions/ADR-TEMPLATE.md)
- [US-045 critical scenarios and tests](docs/testing/US-045-CRITICAL-SCENARIOS.md)
- [US-034 external API reliability](docs/integrations/US-034-EXTERNAL-API-RELIABILITY.md)
- [US-032 Wikidata integration](docs/integrations/US-032-WIKIDATA.md)
- [US-035 external data snapshots](docs/integrations/US-035-EXTERNAL-DATA-SNAPSHOTS.md)
- [US-046 mutation testing](docs/testing/US-046-MUTATION-TESTING.md)
- [Contribution workflow](CONTRIBUTING.md)
- [US-045 critical scenarios and tests](docs/testing/US-045-CRITICAL-SCENARIOS.md)
