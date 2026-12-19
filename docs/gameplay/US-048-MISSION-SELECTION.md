# US-048 — Mission catalog and mission selection

The team sees every mission that the `MissionCatalog` loads and the session creator chooses which one to play.
The second mission (`sealed-archive`) is selectable and starts like any other; no mission is named in the code.

## How it works

- `GET /missions` lists the catalog (`MissionCatalog.findAll()`, in the configured order).
- `GET /game-sessions/{id}/mission-selection` shows the missions, the chosen one, and whether the caller may choose
  (`canSelect`), whether the run has progress to continue (`inProgress`) and whether it is `completed`.
  Every participant gets the same chosen mission, because it is the `missionId` of the session's active `MissionRun`.
- `POST /game-sessions/{id}/mission-selection` (`missionId`) chooses the mission. Only the creator may.
- The room page has an "Επιλογή αποστολής" card (`mission-selection.js`). Members see the creator's choice within
  a few seconds.

## What a choice does to the run

| State of the session | Result |
|---|---|
| No run yet | the first run starts with the chosen mission |
| Run never played (no game progress, no evidence) | it is replaced by a run of the chosen mission, same number; it is not completed and leaves no empty run in the history |
| Run in progress with another mission | `409`; the team continues it (save/resume, US-037) |
| Same mission as the active one | nothing changes |
| Mission completed | a new run of the chosen mission starts; the old run stays readable |

The game starts in the initial room of the chosen mission, and its rooms, puzzles, routes and completion rule come
from that mission's definition.

## No hardcoded mission ids

`NoHardcodedMissionIdsTest` scans `src/main/java`: `"sealed-archive"` appears nowhere and `"laboratory"` only as the
default id of the very first run in `MissionRun`.

## Tests

- `MissionSelectionServiceTest`: selection, start, unplayed/in-progress/completed runs, visibility to members,
  authorization.
- `MissionSelectionControllerTest`: the same through the Spring Security filter chain (403, 404, 400, 409, CSRF).
- `NoHardcodedMissionIdsTest`: no branching on mission ids.
