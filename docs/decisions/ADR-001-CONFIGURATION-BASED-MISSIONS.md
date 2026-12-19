# ADR-001: Configuration-based mission model

- Status: Accepted
- Date: 2026-12-17
- Decision owners: EscapeHub team

## Context

EscapeHub needs to support more than one mission without making the gameplay engine depend on mission-specific
Java classes. Mission content includes rooms, puzzles, stages, route discoveries and completion requirements.

## Options considered

1. Add a Java implementation class and dedicated engine code for every mission.
2. Keep missions hard-coded in services and add a switch per mission.
3. Define mission structure in Spring configuration and validate it through a typed catalog.

## Decision

We use the configuration-based model. Missions are loaded from `escapehub.missions.definitions` in
`src/main/resources/application.yml`, bound to `MissionCatalogProperties`, and validated by
`InMemoryMissionCatalog` at startup.

A mission run stores its mission id and the engine resolves the active run's rooms, puzzles, stages, routes,
inventory and completion rules through the mission catalog. The public API does not expose mission selection;
a new run currently uses the configured default mission.

## Rationale

The configuration model keeps mission content separate from gameplay code and makes invalid definitions fail at
startup instead of at runtime. It also keeps mission-specific text and structure reviewable in configuration.

The implementation supports static and dynamic puzzle definitions and the existing stage/route/completion model.
Puzzle types that do not yet have a configurable implementation remain explicit code capabilities rather than
silently being represented as configuration.

## Consequences

- Adding a conventional mission requires configuration plus, if needed, data for each room and the relevant tests.
- Mission ids are stable and belong to `MissionRun`, which prevents a run from mixing content from another mission.
- Configuration validation catches missing rooms or inconsistent definitions early.
- Mission-specific rewards or puzzle types still require code changes; configuration must not imply support for
  behavior that the engine does not implement.
- `sealed-archive` demonstrates the accepted model and `SecondMissionRunTest` verifies it against the same engine.
