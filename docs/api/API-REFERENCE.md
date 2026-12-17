# EscapeHub API Reference

EscapeHub is a server-rendered web application with a set of JSON/SSE endpoints used by its own pages. This document lists every HTTP endpoint, who may call it and what it returns. Base URL when running locally: `http://localhost:8080`.

## Authentication and authorization

- **Authentication:** form login. `POST /login` with `username` and `password` (page: `GET /login`) creates a server session cookie; `POST /logout` ends it. There are no API tokens.
- **CSRF:** enabled. Every `POST`/`PUT`/`DELETE` request must carry the CSRF token (Thymeleaf forms add it automatically; scripts send it in the `X-CSRF-TOKEN` header taken from the page).
- **Public paths (no login):** `/`, `/login`, `/register`, `/room`, `/error`, `/css/**`, `/js/**`, `/api/v1/health`, `/actuator/health/**`, `/actuator/info`.
- **All other paths require login.** An unauthenticated browser request is redirected to `/login`; the `/api/v1/**` and journal JSON endpoints answer `401`.
- **Authorization:** a game session is visible only to its participants (the creator and players who joined with the join code). A non-participant receives `403`. Starting, saving and resuming mission runs is reserved for the session creator.
- Passwords are never returned by any endpoint.

`{sessionId}` is the UUID of a game session; `{joinCode}` is its six-character join code; `{missionRunId}` is the UUID of a mission run. Where both forms exist, the endpoints are equivalent for participants.

## Common error responses

REST endpoints answer errors as JSON `{"error": "<message>"}` with these statuses:

| Status | Meaning |
|---|---|
| `400` | Invalid or missing parameter/body, unsupported operation, change refused by validation |
| `401` | Not authenticated (JSON endpoints) |
| `403` | Authenticated but not a participant / not the creator |
| `404` | Unknown session, run, puzzle, route or object |
| `409` | Conflict: session/run not active, mission already completed, locked discovery, duplicate evidence |
| `503` | A puzzle depends on an external fact that is currently unavailable |

## Public endpoints

| Method | Path | Description | Response |
|---|---|---|---|
| GET | `/` | Landing page | HTML |
| GET | `/login` | Login form | HTML |
| POST | `/login` | Log in (`username`, `password`, CSRF token) | `302` to the application, or back to `/login?error` |
| POST | `/logout` | Log out | `302` |
| GET | `/register` | Registration form | HTML |
| POST | `/register` | Create an account (`username`, `email`, `password`); duplicate username/email or invalid input redisplay the form with a message | HTML (`register-success` on success) |
| GET | `/room` | Original single-player V0.1 room | HTML |
| GET | `/api/v1/health` | Basic application check | `200` `{"status":"UP","application":"EscapeHub"}` |
| GET | `/actuator/health` | Spring Boot health | `200` `{"groups":["liveness","readiness"],"status":"UP"}` |
| GET | `/actuator/info` | Build information | `200` JSON |

## Game sessions (login required)

Browser form endpoints redirect with flash messages instead of returning JSON.

| Method | Path | Description | Authorization | Response |
|---|---|---|---|---|
| POST | `/game-sessions` | Create a session for the current user | any logged-in user | `302` to `/multiplayer-room?session=<joinCode>` |
| POST | `/game-sessions/join` | Join with parameter `joinCode` | any logged-in user | `302` to the room (or back with an error message for an unknown code) |
| POST | `/game-sessions/{joinCode}/leave` | Leave a session | participant | `302` |
| GET | `/multiplayer-room` | Multiplayer room page (`?session=<joinCode>`) | participant | HTML |
| GET | `/api/room/objects/{objectName}/inspection` | Inspection text of a room object | logged in | `200` JSON, `404` unknown object |
| GET | `/game-sessions/{sessionId}/events` | Server-Sent Events stream: first a `snapshot` event with the full state, then one `update` event per accepted change | participant | `200` `text/event-stream`, `403`/`404` |

## Mission runs

A session has at most one ACTIVE run. A run has its own game state, inventory, puzzles, routes and evidence.

| Method | Path | Description | Authorization | Response |
|---|---|---|---|---|
| POST | `/game-sessions/{sessionId}/mission-runs` | Start a new run (no body; uses the default mission) | creator | `201` run JSON, `403`, `404`, `409` if a run is already active |
| GET | `/game-sessions/{sessionId}/mission-runs` | List the runs of the session | participant | `200` list of runs |
| POST | `/game-sessions/{sessionId}/mission-runs/save` | Explicitly save the active run | creator | `200` |
| POST | `/game-sessions/{sessionId}/mission-runs/resume` | Resume the saved run | creator | `200`, `404`/`409` |
| GET | `/missions` | List the missions loaded from the mission catalog | authenticated | `200` list of `{id, name}` |
| GET | `/game-sessions/{sessionId}/mission-selection` | Missions, the chosen mission, `canSelect`, `inProgress`, `completed` | participant | `200`, `403`, `404` |
| POST | `/game-sessions/{sessionId}/mission-selection` | Choose the mission (form parameter `missionId`) | creator | `200` selection, `400` blank id, `403`, `404` unknown session or mission, `409` run in progress with another mission |
| POST | `/game-sessions/{joinCode}/game` | Enter the game; lazily creates the game of the run | participant | `200` game state |
| GET | `/game-sessions/{joinCode}/game` | Current game state | participant | `200` game state |
| POST | `/game-sessions/{joinCode}/game/room` | Change room; body `{"roomId":"..."}` | participant | `200` game state, `400` unknown room, `409` completed |
| GET | `/game-sessions/{sessionId}/mission` | Mission status | participant | `200` `{sessionId, missionRunId, status, startedAt, completedAt, durationSeconds, missingRequirements}` (`status` is `IN_PROGRESS` or `COMPLETED`; `completedAt` and `durationSeconds` are `null` while in progress; `missingRequirements` is empty once completed); `404`, `409` |
| POST | `/game-sessions/{sessionId}/mission/complete` | Complete the mission when all requirements are met | participant | `200` `{"outcome":"COMPLETED","mission":{sessionId, missionRunId, status, startedAt, completedAt, durationSeconds, missingRequirements}}`; `409` `REQUIREMENTS_NOT_MET` or `ALREADY_COMPLETED` |

After completion every change to room, attributes, puzzles, items or discoveries answers `409`.

## Gameplay: state, items, puzzles, routes

| Method | Path | Description | Response |
|---|---|---|---|
| POST | `/game-sessions/{sessionId}/state` | Request a shared-state change (params `key`, `value`); `progress.*` keys and server-owned keys are refused | `200` accepted update, `400` refused, `409` inactive/completed |
| POST | `/game-sessions/{sessionId}/objects/{objectId}/interactions` | Interact with a room object (param `action`: `pickup`/`collect`) | `200` accepted update, `400`, `409` |
| GET | `/game-sessions/{sessionId}/inventory` | Items collected in the active run | `200` inventory |
| GET | `/game-sessions/{sessionId}/mission-runs/{missionRunId}/inventory` | Inventory of one run (active or finished) | `200` inventory, `404` |
| GET | `/game-sessions/{sessionId}/interactions` | Interaction points with `completed` flag (required items not revealed) | `200` `[{id, description, completed}]` |
| POST | `/game-sessions/{sessionId}/interactions/{interactionId}/use-item` | Use an item (param `item`) on an interaction point | `200` accepted/rejected result, `400` invalid item, `404`, `409` |
| GET | `/game-sessions/{sessionId}/puzzles` | Puzzles available in the current room (prompt, `actionSequence`, `actions`); solutions are never sent | `200` `[{id, prompt, actionSequence, actions}]` |
| POST | `/game-sessions/{sessionId}/puzzles/{puzzleId}/answer` | Submit an answer (param `answer`), always checked on the server | `200` `ACCEPTED` / `REJECTED` / `ALREADY_SOLVED` with feedback; `400`, `404`, `409`, `503` |
| POST | `/game-sessions/{sessionId}/puzzles/{puzzleId}/actions/{actionId}` | Submit one action of an ordered puzzle | `200` result, `400`, `404`, `409` |
| GET | `/game-sessions/{sessionId}/routes` | Branch routes, discoveries and their locked/available state | `200` routes |
| POST | `/game-sessions/{sessionId}/routes/{routeId}/discoveries/{discoveryId}` | Make a discovery | `200` updated routes, `409 LOCKED` if requirements are missing, `403`, `404` |
| GET | `/api/v1/game-sessions/{sessionId}/puzzle-progress` | Common puzzle progress of the team | `200` progress, `401`, `403`, `404` |

## Players on the map

| Method | Path | Description | Response |
|---|---|---|---|
| GET | `/api/v1/game-sessions/{sessionId}/other-players` | Positions of the other participants | `200` list, `401`, `403`, `404` |
| GET | `/api/v1/game-sessions/{sessionId}/player-position` | Own position | `200` `{x, y}`, `204` if none |
| PUT | `/api/v1/game-sessions/{sessionId}/player-position` | Set own position, body `{"x": <number>, "y": <number>}` | `200` position, `400` if `x`/`y` missing |
| DELETE | `/api/v1/game-sessions/{sessionId}/player-position` | Remove own position (leaving the room) | `204` |

## Evidence journal

| Method | Path | Description | Response |
|---|---|---|---|
| GET | `/game-sessions/{joinCode}/journal/view` | Journal page | HTML |
| GET | `/game-sessions/{joinCode}/journal` | Evidence of the active run | `200` list |
| GET | `/game-sessions/{sessionId}/mission-runs/{missionRunId}/journal` | Evidence of one run | `200` list |
| POST | `/game-sessions/{joinCode}/journal` | Add evidence; body `{"evidenceId","title","description","source"}` | `201` entry; `400` missing `evidenceId`, `401`, `403`, `404`, `409` duplicate or inactive session |
| POST | `/game-sessions/{sessionId}/mission-runs/{missionRunId}/journal` | Add evidence to a specific run | same as above |

## Example

```bash
# 1. get a CSRF token and log in (cookie jar keeps the session)
curl -c jar -b jar http://localhost:8080/login -o login.html      # read the _csrf value from login.html
curl -c jar -b jar -d "username=<user>&password=<password>&_csrf=<token>" http://localhost:8080/login
# 2. call an endpoint (GET requests need no CSRF token)
curl -b jar http://localhost:8080/game-sessions/<sessionId>/puzzles
```

Use your own account; no credentials are shipped with the project.
