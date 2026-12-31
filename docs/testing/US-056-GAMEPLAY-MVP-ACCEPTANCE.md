# US-056 – Complete gameplay MVP acceptance

US-056 is an acceptance audit of MVP requirements 3, 4, 5 and 9 with both configured missions. No gameplay
feature was rewritten and no production code was changed: the features accepted in US-042 to US-045 are checked
here together, as one product.

## How the acceptance runs

`GameplayMvpAcceptanceTest` (`src/test/java/com/escapehub/acceptance`) starts the real Spring application context,
so both missions are loaded from `application.yml` exactly as in the running application. A team of two players
(creator and member) then uses the same application services the web controllers call:

1. the creator chooses the mission with the mission selection (US-048) and the member sees the choice,
2. the players pick up items, explore routes, solve puzzles and add clues to the journal in turns,
3. the mission is completed through `MissionCompletionService`, and every earlier completion attempt is refused.

The external fact source is replaced (`@MockitoBean`), so no live API is called.

## Acceptance criteria

| # | Criterion | Evidence in `GameplayMvpAcceptanceTest` | Existing evidence (kept) | Result |
|---|---|---|---|---|
| 1 | The main mission has at least three exploration routes | `theMainMissionHasThreeRoutesTheRequiredPuzzlesAndAFinalStepAcrossRoutes`: `laboratory` has the routes `archive`, `chemistry`, `power` | `BranchRouteServiceTest` | Accepted |
| 2 | There are at least four puzzles/challenges | Same test: the room offers at least four puzzles; `fourDifferentPuzzlesOfTheMainMissionCanReallyBeSolvedInTheGame` solves `chest`, `element-sequence`, `historical-images`, `caesar-secret` and `control-panel` in the game | US-042 room content tests | Accepted |
| 3 | The same mission is completed through at least two different exploration orders | `theMainMissionIsCompletedThroughTwoDifferentExplorationOrders`: two teams, archive route first vs. power route first; the order of the findings differs, the findings and the completed mission are the same | `NonlinearMissionCompletionScenarioTest` (US-045) | Accepted |
| 4 | The shared journal is shared correctly between the team members | `theJournalIsSharedByTheTeamAndBelongsToItsMissionRun`: both players see the same entries of the same run, a duplicate clue is refused, another team sees nothing and cannot read it | `JournalServiceTest`, `ConcurrentJournal*ScenarioTest` (US-045) | Accepted |
| 5 | The final step needs findings of different routes | `theExitStaysLockedUntilTheFindingOfTheLastRequiredRouteIsMade`: with both puzzles and the archive route done the exit stays locked and completion is refused, until the power-route finding is made | `StageActivationTest`, `StageProgressionTest` (US-044) | Accepted |
| 6 | There is a sequential-action puzzle | `theOrderedPuzzleNeedsTheRightOrderAndASecondPlayer`: out-of-order actions are rejected, `switch-on → turn-valve → inspect` is accepted | `SubmitPuzzleActionServiceTest` | Accepted |
| 7 | There is a puzzle that needs the contribution of two different users | Same test: one player alone gets `WAITING_FOR_PLAYERS` and the puzzle stays unsolved; the second player's contribution solves it | `SubmitPuzzleActionServiceTest.twoDifferentPlayersAreRequiredToCompleteThePuzzle` | Accepted |
| 8 | The second mission can be played with the same mechanisms | `theSameTeamChoosesAndCompletesTheSecondMissionAfterTheFirstWithTheSameEngine`: after completing the laboratory the same team selects `sealed-archive`, gets a new run with a new journal (the first one is kept), explores both routes, solves its puzzles, changes room and completes it with the same services | `SecondMissionRunTest`, `MissionSelectionServiceTest` | Accepted |
| 9 | Adding a mission does not require copying the engine logic | `theSecondMissionIsOnlyConfigurationForTheExistingEngine`: `sealed-archive` comes from the catalog, its puzzles are served by the shared puzzle catalog and its exit needs two routes | `NoHardcodedMissionIdsTest`, [US-043](../gameplay/US-043-SECOND-MISSION.md) | Accepted |

## Limitations found

These limits do not fail a criterion, but the team should know them:

- **Journal clues are laboratory-specific.** `EvidenceCatalog` only lists laboratory clues, so the journal of
  `sealed-archive` works but has no clues of its own to collect. Adding clues for a new mission needs a code change.
- The limits already recorded in [US-043](../gameplay/US-043-SECOND-MISSION.md) still apply (puzzle rewards
  and the action-sequence puzzle are defined in code, room items are declared twice).

## How to run

```bash
./mvnw test -Dtest=GameplayMvpAcceptanceTest      # Windows: .\mvnw.cmd test -Dtest=GameplayMvpAcceptanceTest
./mvnw verify                                      # full build, all tests and Checkstyle
```

## Results

`GameplayMvpAcceptanceTest`: 8 tests, 0 failures. Full `./mvnw clean verify` (build, tests, Checkstyle): 643 tests, 0 failures, 0 errors; 29 PostgreSQL-only tests
skipped without `DB_URL`, as before.
