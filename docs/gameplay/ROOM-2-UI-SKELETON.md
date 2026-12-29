# Room 2 — Θάλαμος Πειραμάτων (UI Skeleton & Contracts)

## Scope

Room 2 (`room-2`) is **Exploration Branch A** of *The Abandoned Laboratory*. It shares the exact `960x640` canvas coordinate system, walkable floor bounds (`left: 75, top: 95, right: 885, bottom: 570`), player radius (`18`), and dark-lab palette of Room 1 and Room 3.

Open `/room2-preview.html?session=ABC123` from an authenticated active game session. Move near a blue `i` or yellow `?` marker and press `E` to add its clue to the shared journal or submit the Room 2 puzzle. Use `&room2Debug=1` to show zones, obstacles, door trigger zones, entry points, and anchors.

## Multiplayer status

Player movement in this Room 2 preview is still local to the browser. Other players' positions and movement are not synchronized yet; multiplayer movement wiring remains pending. Entering Room 2 changes the shared game room, and clue recording and puzzle answers use the session-backed APIs.

## Connection Contract (for Player Models & Connections)

- **Room ID:** `room-2`
- **Spawn / Return Entry:** `{ x: 795, y: 420 }`
- **Exit Door:** `door-right` (`side: 'right'`, `targetRoomId: 'room-1'`)
    - `rect`: `{ x: 885, y: 385, w: 30, h: 70 }`
    - `triggerZone`: `{ x: 822, y: 385, w: 60, h: 70 }`
    - `entry`: `{ x: 795, y: 420 }`
- **API:** `EscapeHubRoom2.getSpawn()`, `EscapeHubRoom2.getExitPoints()`, `EscapeHubRoom2.getObstacles()`.

## Layering & Art Contract (for Art Consistency)

- Register per-object sprites via `EscapeHubRoom2.setPainter(id, fn)` for any furniture, floor decor, or door ID in `room2-layout.js`.
- Register environment background/floor layers via `window.EscapeHubRoom2EnvironmentArt = { drawBackground(ctx), drawFloor(ctx) }`.
- Depth-sorted furniture items are exposed via `EscapeHubRoom2.getDepthItems()` for compatibility with `EscapeHubRoomRenderer`.
- After async image loading, call `window.EscapeHubRoom2PreviewRender()` if defined.

## Room 2 Puzzles

| Slot ID | Furniture | Puzzle |
| --- | --- | --- |
| `slot-containment` | `containment-console` | Stabilize containment chamber parameters / pressure code |
| `slot-cipher` | `cipher-workbench` | Decode laboratory specimen log |
| `slot-microscope` | `microscope-station` | Verify biological sample record (cross-room link with Room 3) |

## Cross-Room Hint Spots (Room 1 Handoff + Room 3 Link)

| Hint ID | Furniture | Target Room / Puzzle | Clue Content |
| --- | --- | --- | --- |
| `hint-elements` | `chemical-cabinet` | Room 1 (`element-sequence`) | Ordered element names: Hydrogen → Carbon → Nitrogen → Oxygen (Wikidata atomic numbers) |
| `hint-historical` | `archive-desk` | Room 1 (`historical-images`) | Hans Lippershey telescope (1608), Newcomen engine (1712), Babbage Difference Engine (1822), ENIAC (1946) |
| `hint-switches` | `breaker-panel` | Room 1 (`switch-sequence`) | Symbol order Sun → Star → Moon → Lightning + legend Sun=1, Moon=2, Star=3, Lightning=4 |
| `hint-caesar` | `symbol-board` | Room 1 (`caesar-secret`) | Ciphertext `VHFUHW` + Caesar shift 3 letters backward |
| `hint-room3-link` | `specimen-crates` | Room 3 | Crate manifest referencing the Data Hall archive shelves |
