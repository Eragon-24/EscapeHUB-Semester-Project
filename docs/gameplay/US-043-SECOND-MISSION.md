# US-043 — Second configurable mission

The second mission, `sealed-archive`, is defined only as configuration in `src/main/resources/application.yml`.
No engine code is specific to it. This document records the pre-check, how the mission is built, and how to add
another one.

## Pre-check: what the engine supports today

| Area | What is configurable | Where |
|---|---|---|
| Mission | id, name, initial room, rooms, stages, route map | `escapehub.missions.definitions` (`MissionCatalogProperties`, validated by `InMemoryMissionCatalog`) |
| Answer puzzle | id, title, prompt, solution | `escapehub.puzzles.static-puzzles` |
| External-fact puzzle | id, title, prompt (answer comes from an external API) | `escapehub.puzzles.dynamic` |
| Action-sequence puzzle | **not configurable**: only `control-panel` exists, defined in `InMemoryPuzzleCatalog` | code |
| Stage | required puzzles, required key items, required discoveries, `unlocks-exit` | mission `stages` |
| Branch routes | routes, discoveries, their requirements, the final objective | mission `route-map` |
| Room items | item id and display name | mission `rooms[].items` **and** `escapehub.game-items.rooms` |
| Mission run | a run belongs to one mission (`mission_run.mission_id`, US-039) | `MissionRunService.startNewRun(sessionId, user, missionId)` |
| Completion | exit unlocked and final objective completed, for every mission (US-038) | `MissionCompletion` |

The engine resolves the mission of the active run for rooms, puzzles, stages, routes, inventory and completion, so a
new mission needs no new Java code.

No new puzzle type was added. The second mission uses answer puzzles, route discoveries and stages only.

## The `sealed-archive` mission

- Rooms: `archive-lobby` (start) and `records-hall`.
- Puzzles: `vault-door-code` and `seal-riddle`, both answer puzzles.
- Routes: `records` and `restoration`, two discoveries each. A later discovery needs the earlier one and a solved
  puzzle, so the two routes can be explored in any order.
- The exit stage needs both puzzles and the last discovery of both routes. The final objective is those two
  discoveries. Completing the mission uses the same rule as the laboratory.

## Adding another mission

1. Add the mission under `escapehub.missions.definitions` with a unique id (`[a-z0-9-]{1,32}`).
2. Give it rooms with new, unique room ids and an initial room that exists.
3. Define its puzzles under `escapehub.puzzles.static-puzzles`. Puzzle ids are global, so they must not collide
   with existing ones. A configured puzzle belongs to the `main` route, which every mission accepts.
4. Add a stage with `unlocks-exit: true`. It must require discoveries from at least two routes.
5. Add the routes, their discoveries and the `objective-discovery-ids`. Every puzzle a discovery or stage needs must
   be in one of the mission's rooms.
6. Add every collectible item of the mission to `escapehub.game-items.rooms.<room-id>`.
7. Add a test in the style of `SecondMissionRunTest`. The catalog rejects an invalid mission at startup.

## Limits

- Puzzle rewards are fixed in code (`SubmitPuzzleAnswerService`): only `chest` gives an item. A new mission cannot
  give a key item without a code change, so its stages should not require items.
- Room items are declared twice (mission room and `game-items`). A test checks the second mission only.
- Starting a run of a given mission exists in the service. The public `POST /game-sessions/{id}/mission-runs` endpoint
  does not take a mission id, and adding it is out of scope here (no new public API).
- The room page still has the laboratory layout and obstacles; no UI redesign was made.
