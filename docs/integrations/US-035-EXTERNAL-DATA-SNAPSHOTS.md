# US-035: External data snapshots and refresh policy

## Execution scope and lifetime

External puzzle snapshots are keyed by `MissionRun.id`, plus puzzle id. `MissionRun` is an implemented execution entity: a game session owns one active run at a time, and each run owns its gameplay state. Snapshots are not session-wide and are never reused by a different run, including a later run in the same session.

`PuzzleFactSnapshotService` is the application boundary. On the first request for a dynamic puzzle in a run, it asks the configured `PuzzleFactProvider` for a validated fact, then stores that immutable fact for subsequent prompt rendering and answer validation. The snapshot records the source name and capture time. Failed retrieval is not cached; the existing unavailable-data behavior applies and a later request can retry. Snapshot storage is in process memory and is cleared by an application restart. Durable snapshot storage and save/resume across restarts are not part of this milestone.

## Field classification

For the configured Wikidata puzzle, all provider values used by gameplay are puzzle-critical:

| Value | Use | Policy |
| --- | --- | --- |
| Entity label and clue property (currently element symbol) | Render the clue shown to players | Snapshot per mission run |
| Answer property (currently atomic number) | Validate the submitted answer | Snapshot per mission run |
| Rendered prompt derived from the label and clue | Present the same puzzle clue during the run | Snapshot per mission run |
| Source name and capture time | Diagnostics/reproducibility only; not exposed as gameplay state | Captured with snapshot |

This demo currently consumes no refreshable, non-critical external gameplay fields. Therefore there is no periodic or per-request refresh of Wikidata values. A new mission run is the refresh boundary and captures the then-current provider response. If non-critical external information is added later, it must be represented separately from `PuzzleFact`, fetched fresh per request (no longer than the request), and must not feed answer validation, puzzle state, or route progression.

## Guarantees and limitations

- The puzzle-list endpoint and answer-submission service both resolve the active run id and use its snapshot.
- A provider change after capture cannot change the clue or accepted answer during that run.
- A changed provider response can be captured by a new run without sharing data with the previous run.
- Refreshable information, if introduced under the policy above, cannot mutate the puzzle snapshot or gameplay state.
- The in-memory snapshot cache is process-local. Full persistence/recovery after restart is deferred to save/resume stories US-038 and US-039.

Tests use a changing provider fixture to verify snapshot stability, source/capture metadata, and a distinct capture for a different run.
