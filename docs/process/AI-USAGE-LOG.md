# AI Usage Log

This log records how AI tools are used and how their output is verified. Entries are added or reviewed at the
end of every sprint. It supplements, rather than replaces, the AI declaration and verification field in each PR.

## Sprint 1 - 2026-11-18 to 2026-12-10

| Area | AI contribution | Human verification |
| --- | --- | --- |
| User stories and implementation guidance | AI-assisted suggestions for domain structure, tests and documentation across US-001-US-047. | Team members reviewed diffs, acceptance criteria, tests and merge results. |
| External API reliability | AI-assisted drafts of retry/deadline ideas and test scenarios. | The team reviewed bounded retries, status filtering and deadline behavior, then proved them with `ResilientRequestInterceptorTest`, `RequestThrottleTest` and local stub-server tests. |
| Documentation | AI-assisted drafting of README, integration and testing documents. | Documentation was checked against configuration, endpoints, migrations and test classes. |

## Sprint 2 - 2026-12-11 to 2026-12-17

| Area | AI contribution | Human verification |
| --- | --- | --- |
| US-049 and US-052 follow-up | AI-assisted code/test/documentation changes and PR preparation. | Team review used CI, the relevant test suite and the published documentation. |
| US-053 process artifacts | AI-assisted drafting of this Definition of Done, AI log and ADRs. | Team review will verify that each checklist item and decision matches the repository and CI configuration. |

## Recorded incorrect or incomplete AI proposal

**Proposal:** An AI-assisted snapshot design proposed storing an external puzzle fact as session-wide cached
state and refreshing it on demand.

**Why it was wrong or unsafe:** External facts are gameplay-critical in the laboratory; session-wide reuse would
couple separate mission runs and could let a later fact or answer replace data already used by a first run.
On-demand refresh could also change a clue or accepted answer in the middle of a run.

**How it was detected:** The team compared the proposal with US-035's acceptance scope and the implemented
`MissionRun` entity. Code review and tests required the key to be `(mission_run_id, puzzle_id)`, immutable facts
for the rest of a run, and no fallback or cache when retrieval fails.

**Correction:** `PuzzleFactSnapshotService` now stores a snapshot through
`PuzzleFactSnapshotRepository` for the active mission run. The database key and migration use the mission run id,
and `PuzzleFactSnapshotServiceTest` verifies stability across service instances and separate captures.

**Verification record:** The review is backed by `US-035-EXTERNAL-DATA-SNAPSHOTS.md`,
`PuzzleFactSnapshotServiceTest`, `SnapshotTestRepositoryFactory` and migration `V8__create_puzzle_fact_snapshot.sql`.
