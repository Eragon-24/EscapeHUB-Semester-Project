# Room connections and player models

This page describes how players look in the rooms and how they move between rooms, and what each room owner
has to keep so that both keep working. It does not add puzzles, locks or unlock conditions, and it does not
change the layout of any room.

## Layout of the mission

```
                 [ Final Room ]
                       |  Room 1 door-top
   [ Room 2 ] ---- [ Room 1 ] ---- [ Room 3 ]
     door-right    door-left  door-right    door-left
```

| From | Door | To | Arrives next to | Page |
|---|---|---|---|---|
| Room 1 | `door-left` | Room 2 | `door-right` | `/room2-preview.html` |
| Room 1 | `door-right` | Room 3 | `door-left` | `/room3-preview.html` |
| Room 1 | `door-top` | Final Room | the corridor (final room default entry) | `/final-room` |
| Room 2 | `door-right` | Room 1 | `door-left` | `/multiplayer-room` |
| Room 3 | `door-left` | Room 1 | `door-right` | `/multiplayer-room` |

The way back from the final room belongs to the final room (it has its own exits).

## Files

| File | Role |
|---|---|
| `static/js/player-avatar.js` | `EscapeHubPlayerAvatar`: the one player model of every room. |
| `static/js/room-connections.js` | `EscapeHubRoomConnections`: the connections above, door triggering, arrival points, the page of each room. |
| `static/js/multiplayer-room.js`, `room2-preview.js`, `room3-preview.js` | Use the two modules; no room has its own navigation code. |
| `src/test/js/room-connections.test.js`, `src/test/js/player-avatar.test.js` | Check the connections against the real room layouts and the model. |

## Player models

`EscapeHubPlayerAvatar.draw(ctx, x, y, { name, local, facing })` draws a small character (shadow, legs, body,
head, hair, name tag).

- `(x, y)` is the centre of the collision circle, radius `18`, the same as the movement code. The model needs no
  change to movement or collision.
- The local player is teal and labelled **Εσύ**. Every other player gets a colour from the username, so the same
  person has the same colour in every room.
- `facing` is `down`, `up`, `left` or `right`; `EscapeHubPlayerAvatar.facingFor(dx, dy, previous)` gives it from the
  last movement step.
- The model is drawn in the `actors` layer and sorted by depth with the furniture (`y + radius`), like before.

## How a connection works

1. A door fires when the player **steps into** its `triggerZone`. A player who arrives inside a zone, or keeps
   standing in it, does not bounce back.
2. The next page opens with `?session=<code>&from=<room>&door=<door>`. Only a valid six-character session code is
   passed on.
3. The new room looks up the door the player came through and puts the player at that door's `entry`. If the entry
   is inside the trigger zone or on a blocked spot, the player is moved further into the room until the spot is
   free; if no free spot is found, or the parameters are unknown, the player starts at the room's `spawn`.
4. The room is announced as the shared current room (`POST /game-sessions/{code}/game/room`), so the puzzles of
   that room are offered. Only rooms of the mission configuration are announced: Room 1 as
   `abandoned-laboratory`, Room 2 as `room-2`. Room 3 and the final room are not in `application.yml` yet.
5. Room 1's side doors keep their existing lock state (`STORAGE_KEY` opens `door-left`, `OFFICE_KEY` opens
   `door-right`); a locked door only shows a message. The final room door is always passable. The lock rules
   themselves are not part of this work.

## What room owners need to keep

- **Canvas and floor:** `960×640` canvas, the same floor bounds and player radius `18`.
- **Door ids:** keep the door ids of the table above. Renaming a door breaks its connection (a test fails).
- **Every door** in `roomN-layout.js` has `id`, `side` (`left`, `right`, `top`, `bottom`), `rect`, `triggerZone`,
  `entry` and `targetRoomId`. `targetRoomId` must match the table.
- **`entry` outside `triggerZone`:** put the entry on free floor, outside the trigger zone. Room 1's entries are
  currently inside their zones; the arrival logic moves the player out, but the layout should be fixed by its
  owner.
- **No furniture on a trigger zone or an entry.** The tests check that the arrival point is walkable.
- **Room pages** load `player-avatar.js` and `room-connections.js` before the room script, and draw players with
  `EscapeHubPlayerAvatar.draw`.
- **A new door or room:** add the door to the room layout, then one line to `LINKS` (and the page to `ROOMS`) in
  `room-connections.js`. Do not write navigation code in the room itself.
- **Backend room id:** a room that has puzzles needs a room in the mission configuration and its id in
  `ROOMS[...].backendRoomId`, otherwise its puzzles are not offered after arrival.

## For the layering member

- The model is about 50 px tall above the floor point: head at `y - 18`, name tag at `y - 42`. Furniture drawn in
  front of a player must use the same depth rule (`y + h` of the item).
- Door art can be replaced with the room painter hooks (`setPainter('door-left', ...)`) without changing the
  `rect`, `triggerZone` or `entry` used here.

## Open points for the team

- **Final room:** it uses its own player drawing and its own exits (`left-room`, `right-room`). To use the shared
  model and to return to Room 1, the final room owner loads the two modules, draws with `EscapeHubPlayerAvatar.draw`
  and adds a link for its exit in `room-connections.js`.
- **Room 3 and the final room in the mission configuration:** needed before their puzzles are offered on arrival.
- **Other players in Room 2 and Room 3:** the previews still move only the local player; the positions of other
  players are synchronised in Room 1 only.
