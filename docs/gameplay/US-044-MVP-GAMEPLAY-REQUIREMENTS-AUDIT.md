# US-044 - MVP gameplay requirements audit

## Result

The audit found one gap: the default laboratory mission opened the exit after the chest and key alone. The progression now requires the cabinet-route chest/key and the power-route control-panel finding before the final exit stage activates. The puzzle catalog labels those findings with separate route IDs, and an application test exercises the complete flow. No UI redesign was made.

## Requirement evidence

| Requirement | Implementation | Automated evidence | Result |
| --- | --- | --- | --- |
| Team-shared evidence journal | `JournalService` authorizes active session members and reads/writes entries by the active run; `EvidenceEntry` scopes each clue to its owning `MissionRun`. | `JournalServiceTest.allParticipantsSeeTheSameEntries`, `participantAddsEvidenceThatCreatorAndParticipantSee` | Covered |
| Reveal rules and stage unlock | `Room.inspect` reveals the notebook clue only for the notebook. `EvidenceCatalog` allowlists collectible clues. `StageProgression` and `GameStateService` activate stages only after server-validated requirements; item interaction views do not disclose the required item. | `RoomTest.shouldRevealClueWhenNotebookIsSelected`, `shouldNotRevealClueForObjectWithoutClue`; `StageActivationTest.wrongAnswerActivatesNothing`, `clientCannotActivateAStageThroughTheSharedStateApi`; `UseItemInInteractionServiceTest` | Covered |
| Final step combines different routes | `PuzzleDefinition.routeId` marks `chest` as `cabinet` and `control-panel` as `power`. The `exit` stage requires both puzzle IDs plus `LAB_KEY`. | `StageActivationTest.finalExitRequiresFindingsFromTheCabinetAndPowerRoutes`; `StageProgressionTest.laboratoryWaitsForBothRouteFindingsAndTheChestKeyBeforeActivatingTheExit`; `GameStateServiceTest.exitUnlocksOnlyAfterBothRoutePuzzlesAndPublishesOneTimeProgress` | Gap closed |
| Sequential-action puzzle | `control-panel` requires `switch-on`, `turn-valve`, then `inspect`; out-of-order actions do not advance progress. | `SubmitPuzzleActionServiceTest.wrongOrderIsRejectedWithoutChangingProgressOrCompletingThePuzzle`, `aCorrectButIncompleteSequenceDoesNotCompleteThePuzzle` | Covered |
| Two-user cooperative puzzle | `control-panel` requires two distinct contributors; the second player can contribute after the sequence reaches its final action. | `SubmitPuzzleActionServiceTest.twoDifferentPlayersAreRequiredToCompleteThePuzzle` | Covered |
| Journal/progress isolated by `MissionRun` | Evidence rows and game state are keyed by run ID; a session has one active run, and a new run gets a new `Game`. PostgreSQL evidence also has a run foreign key and `(mission_run_id, evidence_id)` uniqueness. | `JournalServiceTest.evidenceIsIsolatedBetweenTeamsAndMissionRunsAndForeignRunsAreDenied`, `MissionRunServiceTest.keyItemsPuzzlesAndStateAreAlsoOwnedByTheRun`, `playersOfTheSameRunShareItsInventoryWhileDifferentRunsAreIndependent`, `CommonPuzzleProgressServiceTest` | Covered |

## Change made

- Added explicit route IDs to puzzle definitions and assigned the two demo findings to the cabinet and power routes.
- Changed the laboratory exit stage to require both route puzzles and the chest key.
- Added a progression test that confirms neither route alone opens the exit, plus an application test that completes the cabinet puzzle and the cooperative power sequence before opening it.
- Updated the README gameplay summary.

## References

- [PuzzleDefinition.java](../../src/main/java/com/escapehub/puzzle/domain/PuzzleDefinition.java)
- [InMemoryPuzzleCatalog.java](../../src/main/java/com/escapehub/puzzle/infrastructure/InMemoryPuzzleCatalog.java)
- [StageProgression.java](../../src/main/java/com/escapehub/gameplay/domain/StageProgression.java)
- [StageActivationTest.java](../../src/test/java/com/escapehub/gameplay/application/StageActivationTest.java)
- [SubmitPuzzleActionServiceTest.java](../../src/test/java/com/escapehub/gameplay/application/SubmitPuzzleActionServiceTest.java)
- [JournalServiceTest.java](../../src/test/java/com/escapehub/evidence/application/JournalServiceTest.java)
- [MissionRunServiceTest.java](../../src/test/java/com/escapehub/gameplay/application/MissionRunServiceTest.java)
