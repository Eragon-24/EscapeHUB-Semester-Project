# US-035 / US-057: External data snapshots and refresh policy

## Execution scope and lifetime

External puzzle snapshots are keyed by `(mission_run_id, puzzle_id)`. `MissionRun` is the implemented execution entity: a game session owns one active run at a time, and each run owns its gameplay state, journal evidence, and external puzzle snapshots. Snapshots are never shared across runs, including a subsequent run within the same session.

`PuzzleFactSnapshotService` is the application boundary wrapping the reliability-protected `PuzzleFactProvider` (`ResilientPuzzleFactProvider` -> `CompositePuzzleFactProvider` -> Wikidata and correlated Wikidata + Open Library adapters):

- On the first prompt lookup or answer submission for a dynamic puzzle in a `MissionRun`, `PuzzleFactSnapshotService` queries the provider for a validated `PuzzleFact` and persists it once via `PuzzleFactSnapshotRepository.saveIfAbsent(...)`.
- Subsequent prompt renders (`PuzzlePromptService`) and answer validations (`SubmitPuzzleAnswerService`) for the same `(mission_run_id, puzzle_id)` reuse the stored snapshot without calling external APIs again.
- `JdbcPuzzleFactSnapshotRepository` persists snapshots to the active application datasource:
    - **PostgreSQL profile (`postgres`):** durable storage in table `puzzle_fact_snapshot` created by Flyway migration `V8__create_puzzle_fact_snapshot.sql` with primary key `(mission_run_id, puzzle_id)` and foreign key `mission_run_id REFERENCES mission_run(id) ON DELETE CASCADE`. Snapshots survive application and container restarts alongside the `MissionRun` state.
    - **Local profile (`local`):** uses the configured in-memory H2 database (cleared on process exit).
- **Failed lookups are never cached:** if an external API fails, times out, is rate-limited, returns invalid data, or fails cross-source correlation, `PuzzleFactUnavailableException` is thrown (HTTP `503`), no row is written to `puzzle_fact_snapshot`, gameplay state remains untouched, and a later attempt can retry once the provider recovers.

## Field classification

All provider values currently consumed by dynamic puzzles are puzzle-critical and snapshotted per `MissionRun`:

| Dynamic puzzle | External source(s) | Captured puzzle-critical values | Policy |
| --- | --- | --- | --- |
| `element-record` | Wikidata (`WikidataElementFactProvider`) | Rendered prompt (entity label + clue property, e.g. Iron / Fe) and validated answer (e.g. atomic number `26`) | Immutable snapshot per `MissionRun` |
| `archive-record` | Wikidata + Open Library (`CorrelatedArchiveFactProvider`) | Rendered prompt (Wikidata title + Open Library work ID & title) and verified publication year (e.g. `1859`) | Immutable snapshot per `MissionRun` |
| Metadata (`source`, `captured_at`) | Internal diagnostic fields | Provider identifier and capture timestamp | Stored with snapshot for diagnostics/reproducibility; never exposed as gameplay state |

EscapeHub currently consumes no refreshable, non-critical external gameplay fields. There is no background or per-request refresh within an active run; starting a new `MissionRun` is the sole refresh boundary and captures the then-current validated external response. If non-critical external information is introduced in the future, it must remain separate from `PuzzleFact` and `puzzle_fact_snapshot` and must never influence answer validation or progression.

## Guarantees and acceptance verification

- **Run-scoped immutability:** A provider change or outage after capture cannot alter the prompt or accepted answer during the active `MissionRun`.
- **Cross-run isolation & refresh:** A different `MissionRun` captures its own fresh snapshot without modifying earlier runs.
- **No state corruption on API failure:** Provider outages, timeouts, malformed payloads, and correlation mismatches leave `GameState`, published events, and `puzzle_fact_snapshot` unchanged.
- **Bounded reliability policy (US-034):** All external calls share finite connect/read/total deadlines, bounded `GET` retries with capped exponential backoff, per-host rate limiting (`RequestThrottle`), safe logging without secrets/payloads, and descriptive `User-Agent` headers.

All automated acceptance tests use stubs, fixtures, or local stub HTTP servers and never call live external APIs:

| Test class | Acceptance coverage |
| --- | --- |
| `PuzzleFactSnapshotServiceTest` | Snapshot stability within a run, source/capture metadata, distinct capture across runs (`element-record`) |
| `ExternalDataSnapshotAcceptanceTest` | End-to-end `MissionRun` snapshot immutability, cross-run refresh, and non-caching/state safety on failure for correlated `archive-record` (Wikidata + Open Library) |
| `ExternalFailureKeepsGameStateTest`, `ExternalFailureMissionScenarioTest` | Provider outage, timeout, malformed payload, and slow source do not mutate gameplay state or block mission completion |
| `ExternalApiFailureSimulationTest`, `ResilientRequestInterceptorTest`, `RequestThrottleTest`, `ExternalApiPropertiesTest`, `ExternalApiWiringTest` | Connect/read/total deadlines, bounded retries, per-host rate limiting, `User-Agent`, safe diagnostics, and Spring wiring |