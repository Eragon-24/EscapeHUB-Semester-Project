# EscapeHub – Architecture

Status: describes the implemented structure (modular monolith). It is not an approved Architecture Decision Record; record significant decisions as ADRs.

## Architecture style

Modular monolith: one Spring Boot application, organized into feature modules with clear boundaries.

## Layers inside a feature module

- `web`: MVC controllers and request/response DTOs.
- `application`: use-case orchestration and application services.
- `domain`: domain rules and domain models.
- `infrastructure`: persistence adapters and external technical integrations.

## Modules

- `user`: accounts and authentication-related application behavior.
- `team`: team domain code (teams, memberships); no web layer yet.
- `mission`: mission catalogue and mission definitions.
- `gameplay`: game sessions, mission runs, rooms, inventory, route exploration and game actions.
- `puzzle`: puzzle definitions, validation and unlocking rules.
- `evidence`: evidence definitions and collected evidence journal.
- `progress`: route, puzzle and mission progress.
- `integration`: public API clients and stable API snapshots.
- `common`: shared technical concerns only; avoid turning it into a dumping ground.

## Data and infrastructure

- PostgreSQL is the relational database of the `postgres` profile and of the Docker Compose distribution.
- Persistence uses JDBC/JPA adapters; Flyway migrations (`V1`–`V11`) create and evolve the schema (`ddl-auto: validate`).
- The default `local` profile uses in-memory storage/H2 so the project starts without Docker.
- Use the `postgres` profile with the root `compose.yaml` database for PostgreSQL development, or the [distribution](../../distribution/README.md) to run everything in Docker.

## External APIs

Wikidata and Open Library are the integrated sources. External calls must be made server-side, with timeouts, error handling, request limits and stable snapshots/fixtures.

Puzzle-critical external facts are captured by the application-level snapshot service and stored through JDBC per `MissionRun`; refresh policy and database lifetime are documented in [US-035](../integrations/US-035-EXTERNAL-DATA-SNAPSHOTS.md).

The implementation decisions are recorded in [ADR-001](../decisions/ADR-001-CONFIGURATION-BASED-MISSIONS.md)
for configurable missions and [ADR-002](../decisions/ADR-002-EXTERNAL-DATA-SNAPSHOTS.md) for external data snapshots.

## Security

Spring Security protects the application: form login, BCrypt password hashing, CSRF protection and authenticated access to every gameplay endpoint; participation in a session is checked in the application services. Public paths and the response conventions are listed in the [API reference](../api/API-REFERENCE.md). The application has not had a production security review.

## Known limitations

- The `team` module has no web layer; mission selection is not exposed through the API (a new run uses the default mission).
- With the `local` profile all data is in memory and is lost on restart.
