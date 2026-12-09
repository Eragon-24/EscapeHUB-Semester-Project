# US-046 - Mutation Testing Report

**Scope:** Mission rules, progression, puzzle completion, mission catalog and evidence  
**Date:** 2026-12-09

## Tooling and execution

- PIT 1.30.1 with `pitest-junit5-plugin` 1.2.3
- Maven Wrapper 3.9.9; Java 25.0.5.1
- Command: `.\mvnw.cmd -Pmutation-testing test-compile org.pitest:pitest-maven:mutationCoverage -B -ntp`

Initial inspection found PIT already configured in `pom.xml` and no prior report. This work narrowed its targets rather than adding another mutation tool. The current checkout path contains non-ASCII characters. PIT's forked test minion could not load test classes from that path, so the valid run used an ASCII-only temporary copy. An earlier run from the original path reported 1,312 `NO_COVERAGE` mutants and is excluded from these results.

## Scope examined

- `com.escapehub.gameplay.application`: `BranchRouteService`, `GameStateService`, `InventoryService`, `MissionCompletionService`, `MissionRunService`, `SharedStateService`, `SubmitPuzzleActionService`, `SubmitPuzzleAnswerService`, `UseItemInInteractionService`
- `com.escapehub.gameplay.domain`: `BranchRoute`, `ExitAccessService`, `Game`, `ItemInteractionCatalog`, `ItemInteractionRule`, `MissionCompletion`, `MissionRun`, `MissionRunStatus`, `MissionSnapshot`, `MissionStage`, `RouteDiscovery`, `RouteMap`, `RoomExit`, `StageProgression`
- `com.escapehub.puzzle.domain.*` and `CommonPuzzleProgressService`
- `com.escapehub.mission.domain.*`, `InMemoryMissionCatalog`, `MissionCatalogProperties`
- `com.escapehub.evidence.domain.*` and `JournalService`

PIT test selectors are limited to puzzle, gameplay, mission and evidence `*Test` classes. There is no separate implemented progress package; puzzle progress is covered by `CommonPuzzleProgressService` and gameplay progression rules.

## Results

| Measure | Result |
|---|---:|
| Mutants generated | 636 |
| Killed | 571 (90%) |
| Survived | 16 |
| No coverage | 49 |
| Timed out / non-viable / run errors | 0 / 0 / 0 |
| Mutated-class line coverage | 1,185 / 1,332 (89%) |
| Test classes examined / test executions | 60 / 1,663 |
| PIT test strength | 97% |
| PIT build | Passed; about 3m24s |

No minimum score was required. The 49 no-coverage mutants are reported as such, not counted as equivalent or killed.

## Representative survived mutants

- `GameStateService.completePuzzle`: PIT replaces the existing `Optional.empty()` return on the already-completed path with `Optional.empty()`. This is equivalent.
- `SharedStateService.applyChange` and `interact`: removing the local participant check survives because these flows subsequently call `gameStates.enterGame`, which performs participant validation. The authorization checks remain in production; existing outsider tests continue to pass.
- `MissionRunService.saveRun`: replacing the active-run/snapshot-ID predicate with `true` survives. It is a defensive consistency check; the test suite does not construct an inconsistent persisted active-run/snapshot pair. This is not classified as equivalent for corrupted or inconsistent repository data.

Other survivors include unasserted return values, validation branches and defensive checks. They were reviewed without changing production logic merely to improve the score.

## Focused test improvements

Added coverage for run-scoped journal search, evidence text length limits, invalid mission IDs, incompatible puzzle answer modes, remaining-puzzle counts, the maximum shared-state value length, mission-run resume authorization and repository preconditions, action-sequence progress/contributor notifications, inventory ordering, and returned game-state snapshots. These tests target observable behavior; no production logic was changed for score.

## Required build checks

- `.\mvnw.cmd test -B -ntp` — passed: 527 tests, 0 failures, 0 errors, 23 skipped.
- `.\mvnw.cmd verify -B -ntp` — passed; Checkstyle reported 0 violations. It printed existing warnings in unrelated source/tests.
- PIT command above — passed with the results recorded in this report.

The HTML/XML output is generated under `target/pit-reports/`; rerun the documented PIT command to refresh it.
