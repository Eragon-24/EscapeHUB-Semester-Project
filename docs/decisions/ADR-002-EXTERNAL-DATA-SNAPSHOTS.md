# ADR-002: External data snapshots and refresh policy

- Status: Accepted
- Date: 2026-12-17
- Decision owners: EscapeHub team

## Context

Wikidata and Open Library provide external facts used by puzzles. A provider response must not change the clue or
accepted answer while a mission run is in progress, and an unavailable provider must not block unrelated gameplay
or invent an answer.

## Options considered

1. Fetch and validate external facts on every puzzle request.
2. Cache facts globally for the application lifetime.
3. Capture a validated fact once per mission run and puzzle, and reuse that immutable snapshot.

## Decision

We use per-mission-run snapshots. `PuzzleFactSnapshotService` asks the configured `PuzzleFactProvider` for a
validated fact on first use, then stores it with `(mission_run_id, puzzle_id)` through
`PuzzleFactSnapshotRepository`. The JDBC implementation uses migration `V8` and the configured datasource.

Failed retrieval is not cached. A later request may retry. New runs may capture a new provider value. Provider
data is not refreshed periodically or on every request. The local H2 profile keeps snapshots only for the life
of the process; the PostgreSQL profile stores them durably.

## Rationale

Run-scoped snapshots provide one stable clue and answer for a mission run and isolate different runs. They reduce
provider calls, prevent in-run drift and avoid global state keyed only by puzzle id.

The result remains inside the application puzzle boundary. External data is server-side, bounded and validated;
it is not sent to or trusted by browser code. No fallback or invented answer is permitted.

## Consequences

- Separate runs can observe provider changes, while each run remains internally stable.
- Snapshot metadata is available for diagnostics and reproducibility but is not gameplay state.
- A full save/resume workflow for matching run and gameplay state remains a separate concern.
- A provider outage does not alter gameplay state or unlock puzzles.
- Non-critical refreshable external information should remain separate and must not feed puzzle answers or
  progression.
