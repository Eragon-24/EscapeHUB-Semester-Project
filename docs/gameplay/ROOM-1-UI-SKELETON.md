# Room 1 UI skeleton

Room 1 is the starting area of the abandoned laboratory. The browser canvas includes its floor plan, furniture placeholders, door anchors, puzzle-slot markers, and hint spots. This is a visual layout only: it does not add puzzle logic, room transitions, or new backend movement rules.

Open `/multiplayer-room?room1Debug=1` to view the debug overlay, including zones, collision bounds, door trigger zones, entry points, anchors, and the spawn point.

## Files and layering

| File | Role |
|---|---|
| `src/main/resources/static/js/room1-layout.js` | Room bounds, spawn, zones, furniture, doors, puzzle slots, and hint spots. |
| `src/main/resources/static/js/room1-skeleton.js` | Placeholder renderer, painter hooks, and layout data accessors. |
| `src/main/resources/static/js/multiplayer-room.js` | Existing canvas rendering, player movement, and legacy-object fallback drawings. |
| `src/main/resources/templates/multiplayer-room.html` | Loads the layout and skeleton before the room renderer. |
| `src/test/js/room1-layout.test.js` | Checks geometry, reachability, painter hooks, and backend-aligned obstacles. |

The painter hook can replace a new placeholder or a legacy object while preserving its stable layout ID:

```javascript
EscapeHubRoom1.setPainter('lab-bench', function (ctx, item) {
    ctx.drawImage(benchImage, item.x, item.y, item.w, item.h);
    return true;
});
```

Returning `true` suppresses the existing fallback drawing. Returning `false` (or any other value) leaves the fallback in place. Legacy IDs available through this hook are `lab-bench`, `notebook`, `chest`, and `door-top`.

The intended back-to-front order is `floor`, `floorDecor`, `furniture`, `wall`, `markers`, `actors`, and `overlay`. New room objects are visual-only and do not block movement. The three legacy obstacles—the bench, chest, and top doorway—remain aligned with `RoomMovementValidator`; update both layout and backend together if those collision bounds change.

## Doors

`EscapeHubRoom1.getExitPoints()` exposes door IDs, target-room placeholders, trigger zones, and return entry positions. The top door is labelled **Τελικό δωμάτιο** and shown as an entrance; its visual does not represent an exit lock. The left/right doors and top door are layout anchors only: this UI skeleton does not implement transitions or locking.

## Scope

Puzzle rules, lock/unlock mechanics, room transitions, and backend movement changes are intentionally out of scope. Add matching backend movement rules before making new furniture collidable.