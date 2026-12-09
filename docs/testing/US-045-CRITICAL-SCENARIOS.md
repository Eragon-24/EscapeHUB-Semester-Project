# US-045 – Critical acceptance and concurrency tests

This page lists the five critical scenarios of the assignment, where each is tested and what the test proves.
Existing tests were kept as they are; only the missing ones were added, in the package
`com.escapehub.acceptance` (`src/test/java/com/escapehub/acceptance`).

None of these tests calls a live public API. The external source is a stub (`ScenarioStack.externalSource`), and the
older reliability tests use a local HTTP server.

## Scenario table (AC1, AC2)

| # | Scenario | Test class → method | What it proves |
|---|---|---|---|
| 1 | Mission state transitions: evidence revealed, stages unlocked, completion | `MissionStateTransitionsScenarioTest` → `theMissionGoesFromStartToCompletionThroughEveryExpectedState` | Start → discoveries (nothing unlocks) → chest unlocks stage `exit` → final objective → completion; the missing requirements and the published updates are exactly the expected ones, in order. |
| | | `MissionStateTransitionsScenarioTest` → `aSecondStageUnlocksIndependentlyOfTheExit` | Stage `lab-power` unlocks without unlocking the exit. |
| | | `MissionStateTransitionsScenarioTest` → `afterTheCompletionTheStateIsFrozenButStillReadable` | After completion every change is refused and the state is still readable. |
| | | already existing: `StageActivationTest`, `MissionCompletionServiceTest`, `MissionCompletedGuardTest` | Single transitions in detail. |
| 2 | Same mission completed by at least two different orders | `NonlinearMissionCompletionScenarioTest` → `everyOrderCompletesTheMission` (3 orders) | Chest first; routes first and chest last; power route first and chest in the middle. All reach `COMPLETED`. |
| | | `NonlinearMissionCompletionScenarioTest` → `theOrdersReallyDifferAndStillEndInTheSameMission` | The three orders publish different sequences, yet the final mission is identical (AC3). |
| | | `NonlinearMissionCompletionScenarioTest` → `aRefusedStepDoesNotChangeTheRun` | A locked discovery or an early completion changes and publishes nothing. |
| | | already existing: `BranchRouteServiceTest` (all 6 route orders) | Order of the routes alone. |
| 3 | Failure, delay or unexpected response of an external API | `ExternalFailureMissionScenarioTest` → `aFailingSourceChangesNothingAndTheMissionCanStillBeCompleted` | A failing source neither accepts nor rejects the answer, changes and publishes nothing, and the mission can still be completed. |
| | | `ExternalFailureMissionScenarioTest` → `anUnexpectedResponseOrCrashIsContainedAndChangesNothing` | An unexpected error inside an adapter is contained. |
| | | `ExternalFailureMissionScenarioTest` → `aSlowSourceDoesNotBlockTheOtherPlayersAndItsAnswerIsStillValidatedAfterwards` | A hanging lookup does not block the other players; the answer is validated when it arrives. |
| | | `ExternalFailureMissionScenarioTest` → `aWrongAnswerIsStillRejectedOnceTheSourceIsBack` | After recovery a wrong answer is still rejected. |
| | | already existing: `ExternalApiFailureSimulationTest`, `ExternalFailureKeepsGameStateTest` | Timeouts, retries, deadline, rate limit with a local HTTP server (AC4). |
| 4 | Attempt to bypass the unlock rules with a direct backend request | `UnlockBypassScenarioTest` (6 tests) | Direct completion, forged `game.*`/`progress.*` writes, the exit door without a key, a wrong chest code, "exit only" completion, outsiders and missing CSRF: all refused, nothing unlocked (AC5). |
| | | already existing: `BackendSecurityValidationIntegrationTest` | Locked rooms, routes, puzzles and items. |
| 5 | Two players update the shared evidence journal at the same time | `ConcurrentJournalScenarioTest` (6 tests, 40 rounds each) | Real parallel calls (barrier + threads); see below. |
| | | `ConcurrentJournalHttpScenarioTest` (2 tests) | The same through the real security filter chain: `201`+`201`, or `201`+`409`. |
| | | `ConcurrentJournalPostgresScenarioTest` (2 tests, needs `DB_URL`) | The same against PostgreSQL and its unique constraint. |

## Concurrency (AC6, AC7)

The calls are released together by a `CyclicBarrier`, so they really overlap, and each check runs 40 times on fresh
teams (10 on PostgreSQL). The tests check that

- both players belong to the same session and the entries belong to the same `MissionRun`,
- two **different** clues are both kept (no lost update),
- the **same** clue is stored once; the player who is second gets `DuplicateEvidenceException` (`409`) and nothing
  changes. This is the explicit conflict policy: *a clue is unique inside a mission run, the first one stored wins,
  the other request is refused*,
- no duplicate or conflicting entry exists afterwards, and another team's journal is untouched,
- journal updates and gameplay happening together do not lose each other,
- a team without a mission run yet still ends with exactly one run.

### Defect found and fixed

The last point failed on PostgreSQL: when two players wrote to the journal at the same moment and the team had no
`MissionRun` yet, both created it and one got a `DuplicateKeyException` (a server error). `JournalService.activeRun`
now reads the existing run again when the creation fails because the other player was first.

## Other acceptance criteria

- **AC8**: the basic tests need no live API (stub source, local server, in-memory repositories).
- **AC9**: no existing test was removed or weakened.

## Results

Full `mvn clean verify` (build, tests, Checkstyle): 546 tests, 0 failures, 0 errors. With PostgreSQL (`DB_URL` set) none is skipped; without it 25 PostgreSQL-only tests are skipped, as before.
