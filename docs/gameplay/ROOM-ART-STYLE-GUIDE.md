# Room Art Style Guide

## 1. Purpose

This document defines the shared visual direction and rendering conventions for all four EscapeHUB rooms.

**Theme:** Psychological Horror — The Abandoned Laboratory.

All rooms must follow the same visual identity while retaining their own environmental characteristics.

The objective is to create a consistent, immersive environment without making every room look identical.

## 2. Visual Direction

The game uses a 2D top-down perspective.

The atmosphere should communicate:
- An abandoned scientific facility.
- Isolation and psychological tension.
- Artificial and limited lighting.
- Old, damaged and poorly maintained equipment.
- Environmental storytelling through objects and surroundings.

Avoid overly bright, clean or cartoon-like visuals.

Visual details should support the atmosphere without making interactive objects difficult to recognize.

## 3. Shared Color Palette

The initial palette follows the existing Room 1 implementation.

| Purpose | Color | Hex |
|---|---|---|
| Main background | Dark blue-black | `#101720` |
| Room floor | Dark grey | `#30393e` |
| Walls and borders | Steel blue-grey | `#5d6f7d` |
| Wooden objects | Dark brown | `#695038` |
| Technology and equipment | Muted cyan | `#57919c` |
| Important highlights | Aged yellow | `#e2ba5d` |
| Text | Light grey | `#dce1dc` |

Rooms may introduce additional colors when required by their environment, but the overall palette must remain visually consistent.

## 4. Environment and Materials

Common materials should follow consistent visual rules:

- **Metal:** dark, desaturated grey with worn edges.
- **Wood:** faded brown with visible signs of deterioration.
- **Glass:** dark, slightly tinted and occasionally damaged.
- **Technology:** muted cyan or green indicators.
- **Paper:** aged beige or yellowish surfaces.
- **Walls:** dark industrial materials with signs of wear.

Room-specific decorations should reinforce the identity of each room while respecting the shared visual direction.

## 5. Rendering and Layering Convention

All rooms should follow the same back-to-front rendering order:

1. **Background:** room environment and structural elements.
2. **Floor:** floor texture, tiles and ground decorations.
3. **Back Objects:** objects that remain behind the player.
4. **Depth-Sorted Objects and Players:** objects and players sorted by vertical depth.
5. **Foreground:** elements that visually overlap the player.
6. **Effects and Lighting:** shadows, lighting and atmospheric effects.
7. **Interaction and Debug Overlay:** interaction indicators and development information.

The rendering system must support objects appearing either behind or in front of players.

For depth sorting, use a consistent reference point:
- Objects: their bottom/base position.
- Players: their feet position.

Objects that require partial player occlusion may be separated into back and foreground visual elements.

## 6. Coordinate and Asset Conventions

- Use the existing Room 1 canvas (`960 × 640`) as the initial coordinate reference, not as a mandatory resolution for every future room.
- Each room must define its own layout, object positions and dimensions.
- Rendering code should not contain room-specific hardcoded coordinates when those values belong in layout data.
- Reusable visual elements should be implemented as shared components or painters.
- Object IDs must remain stable so rendering, interaction and room-specific data can refer to the same objects.
- Room-specific layouts must remain separate from shared rendering logic.
- Asset dimensions and scaling should be handled consistently by the shared rendering system.

## 7. Player and Object Visibility

- Players must remain recognizable against all room backgrounds.
- Important interactive objects must be visually distinguishable.
- Foreground elements may overlap players but must not make them impossible to follow.
- Interaction indicators must remain readable.
- Shadows should communicate object placement and depth without obscuring important details.
- Player rendering must remain compatible with the player models and movement implementation.

## 8. Shared Rendering Architecture

The shared rendering system should separate:

- Room layout data.
- Background and floor rendering.
- Object rendering.
- Player rendering and depth sorting.
- Foreground rendering.
- Lighting and visual effects.
- Interaction and debug overlays.

Room-specific implementations should provide layout data and visual assets without duplicating the common rendering pipeline.

The existing `EscapeHubRoom1.setPainter(id, fn)` mechanism is an initial integration point, not necessarily the final shared API.

## 9. Integration Requirements

All four room implementations must:

- Follow the same visual direction.
- Use the shared color palette where appropriate.
- Follow the same rendering order.
- Use consistent object and player depth conventions.
- Support the common rendering system.
- Preserve existing movement, collision and interaction behavior.
- Keep room-specific layout data independent.
- Coordinate asset and rendering requirements with the player-models and room-connections implementation.

## 10. Definition of Done

The visual consistency work is considered complete when:

- All four rooms follow the agreed Art Style Guide.
- The common rendering pipeline can render all four layouts.
- Players can correctly appear behind and in front of objects.
- Foreground elements work consistently.
- Shared visual components can be reused between rooms.
- Existing gameplay and collision behavior remains functional.
- The final result has been checked across all four rooms.

## 11. Initial Rendering API Contract

The shared rendering engine is implemented in
`src/main/resources/static/js/room-renderer.js`.

It exposes `window.EscapeHubRoomRenderer`:

- `sortByDepth(items)`: returns a new array sorted from back to front.
- `renderFrame(context, layers)`: executes the shared rendering pipeline.

Each depth-sorted item must provide:

- `id`: stable object or actor identifier.
- `depth`: finite vertical depth value.
- `draw(context, item)`: drawing function.

The room adapter is responsible for calculating the depth reference point.
For ordinary objects this should represent their bottom/base position.
For players it should represent their feet position.

Equal depth values preserve insertion order.

The renderer is independent of room layout, player movement, collision detection
and gameplay state. Room-specific code supplies the drawing callbacks and
depth-sorted items.

## 12. Room 1 Renderer Integration

Room 1 uses the shared `EscapeHubRoomRenderer` for its depth-sorted objects and
player rendering.

- Ordinary furniture uses `y + h` as its depth reference.
- Players use `y + playerRadius` as their feet reference.
- Wall-mounted furniture and door structures remain in the room background pass.
- Furniture with `layer: 'foreground'` is drawn after depth-sorted actors.
- Interaction markers and the debug overlay are drawn after the scene.

The existing movement, collision and multiplayer position synchronization are
unchanged. Legacy objects retain their original rendering path in this first
integration step.

## 13. Explicit Room 1 Rendering Passes

Room 1 supplies separate callbacks to the shared renderer:
- `drawBackground`: outer canvas and room frame.
- `drawFloor`: floor fill, grid, floor decorations and room boundary.
- `drawBack`: structural door and wall-mounted elements.
- `getDepthItems`: ordinary furniture, legacy furniture groups and players.
- `drawForeground`: room elements marked with `layer: foreground`.
- `drawOverlay`: puzzle/hint markers and the optional debug overlay.

The legacy lab bench and notebook share `depthGroup: lab-bench`. They are drawn
together in their original visual order and use the bench bottom edge as their
depth reference. The chest is a separate depth-sorted object.

The top door and wall-mounted elements remain in the back-object pass because
they are structural room elements, not floor-level furniture.

## 14. Room 1 Movement Collision Convention

Solid floor-level furniture must block player movement.

The following objects have matching frontend and backend rectangular obstacles:
lab bench, chest, chemical shelf, fume hood, power console, lab table,
old computer and crates.

The notebook is a surface object placed on the lab bench and does not have
an independent collision rectangle.

Wall-mounted elements and floor decorations do not block movement unless
their room layout explicitly defines a floor-level collision footprint.

The client obstacle list and the server RoomMovementValidator must remain
aligned. Server-side validation remains authoritative.
