/*
 * Room 1 (hub / spawn) - layout data.
 *
 * Layout data only: coordinates, ids and labels. It contains no puzzle logic, no locks and
 * no room-to-room transition.
 *
 * Coordinates are canvas pixels (960x640), the same system as multiplayer-room.js.
 *   - Layering / sprites: replace the placeholders with EscapeHubRoom1.setPainter(id, fn)
 *     (see room1-skeleton.js) or adjust the rects here. Do not rename ids.
 *   - Connections: use doors[].triggerZone / entry / targetRoomId.
 *
 * Entries marked legacy:true retain the existing multiplayer-room.js fallback drawings and can
 * be replaced through the renderer's painter hook. Collidable legacy entries mirror the backend
 * obstacles (RoomMovementValidator); the layout test checks their collision coordinates.
 */
(function (root) {
    'use strict';

    var PLAYER_RADIUS = 18;

    // Walkable floor area (same as RoomMovementValidator.ROOM_*).
    var BOUNDS = { left: 75, top: 95, right: 885, bottom: 570 };

    // Spawn point (same as the initial localPlayer in multiplayer-room.js).
    var SPAWN = { x: 480, y: 490 };

    // Draw order, back to front. Players are drawn after 'markers'.
    var LAYERS = ['floor', 'floorDecor', 'furniture', 'wall', 'markers', 'actors', 'overlay'];

    // Thematic zones - for discussing puzzle placement and for the debug overlay.
    var ZONES = [
        { id: 'zone-spawn', label: 'Εκκίνηση', rect: { x: 380, y: 440, w: 200, h: 130 } },
        { id: 'zone-bench', label: 'Περιοχή πάγκου', rect: { x: 75, y: 95, w: 350, h: 200 } },
        { id: 'zone-storage', label: 'Αποθήκευση', rect: { x: 550, y: 95, w: 335, h: 215 } },
        { id: 'zone-power', label: 'Ρεύμα', rect: { x: 400, y: 315, w: 160, h: 100 } },
        { id: 'zone-west', label: 'Δυτική πτέρυγα', rect: { x: 75, y: 300, w: 260, h: 270 } },
        { id: 'zone-east', label: 'Ανατολική πτέρυγα', rect: { x: 640, y: 330, w: 245, h: 240 } }
    ];

    // New furniture is visual-only until its collision rules are added to the backend.
    // style => placeholder colours (see STYLES in room1-skeleton.js).
    var FURNITURE = [
        // --- legacy drawings; collidable rectangles mirror the backend ---
        { id: 'lab-bench', label: 'Πάγκος', legacy: true, collidable: true, depthGroup: 'lab-bench',
            x: 150, y: 180, w: 270, h: 110, style: 'wood' },
        { id: 'notebook', label: 'Σημειωματάριο', legacy: true, collidable: false, depthGroup: 'lab-bench',
            x: 272, y: 207, w: 42, h: 32, style: 'board' },
        { id: 'chest', label: 'Σεντούκι', legacy: true, collidable: true,
            x: 680, y: 195, w: 140, h: 110, style: 'wood' },

        // --- new visual-only placeholders ---
        { id: 'chem-shelf', label: 'Ράφι αντιδραστηρίων', collidable: false,
            x: 560, y: 98, w: 130, h: 36, style: 'metal' },
        { id: 'fume-hood', label: 'Απαγωγός αερίων', collidable: false,
            x: 735, y: 98, w: 125, h: 56, style: 'glass' },
        { id: 'power-console', label: 'Κονσόλα ρεύματος', collidable: false,
            x: 420, y: 335, w: 120, h: 60, style: 'console' },
        { id: 'lab-table', label: 'Τραπέζι πειραμάτων', collidable: false,
            x: 190, y: 395, w: 150, h: 55, style: 'metal' },
        { id: 'old-computer', label: 'Παλιός υπολογιστής', collidable: false,
            x: 725, y: 500, w: 125, h: 55, style: 'console' },
        { id: 'crates', label: 'Κιβώτια', collidable: false,
            x: 100, y: 495, w: 100, h: 60, style: 'crate' },

        // --- wall-mounted / non-blocking ---
        { id: 'wall-terminal', label: 'Τερματικό', collidable: false, layer: 'wall',
            x: 77, y: 190, w: 22, h: 64, style: 'console' },
        { id: 'blackboard', label: 'Πίνακας', collidable: false, layer: 'wall',
            x: 330, y: 548, w: 300, h: 20, style: 'board' },
        { id: 'wall-poster', label: 'Αφίσα', collidable: false, layer: 'wall',
            x: 861, y: 230, w: 22, h: 70, style: 'board' }
    ];

    // Floor decoration (no collisions).
    var FLOOR_DECOR = [
        { id: 'spawn-mat', kind: 'mat', x: 405, y: 465, w: 150, h: 85 },
        { id: 'power-hazard-frame', kind: 'hazard', x: 400, y: 318, w: 160, h: 96 }
    ];

    // Puzzle slots - placeholders ONLY. Puzzle logic and solving belong to other members.
    // anchor: where the "?" marker is drawn and where a puzzle can later attach.
    var PUZZLE_SLOTS = [
        { id: 'slot-unlock-left', furnitureId: 'wall-terminal', anchor: { x: 112, y: 222 },
            note: 'Per the team sketch: the Room 1 puzzle that unlocks the left door (Room 2).' },
        { id: 'slot-chest', furnitureId: 'chest', anchor: { x: 806, y: 210 },
            note: 'Existing chest puzzle (puzzle id: chest).' },
        { id: 'slot-power', furnitureId: 'power-console', anchor: { x: 530, y: 347 },
            note: 'Free slot - related to the power of the final room (lightning bolt in the sketch).' },
        { id: 'slot-lab-table', furnitureId: 'lab-table', anchor: { x: 330, y: 407 },
            note: 'Free slot - experiment / test tubes.' },
        { id: 'slot-terminal', furnitureId: 'old-computer', anchor: { x: 840, y: 512 },
            note: 'Free slot - code / files on the computer.' }
    ];

    // Points of interest that can hold hints. The hint text is not defined here; it belongs to
    // the content/backend side, like the notebook.
    var HINT_SPOTS = [
        { id: 'hint-notebook', furnitureId: 'notebook', anchor: { x: 326, y: 212 },
            note: 'Existing notebook (inspection id: Παλιό Σημειωματάριο).' },
        { id: 'hint-blackboard', furnitureId: 'blackboard', anchor: { x: 618, y: 558 },
            note: 'Board with notes / symbols.' },
        { id: 'hint-poster', furnitureId: 'wall-poster', anchor: { x: 846, y: 265 },
            note: 'Safety poster with symbols.' }
    ];

    // Doors to other rooms. Visual anchors ONLY - no lock and no transition.
    //   rect         : visual door frame (inside the wall thickness)
    //   triggerZone  : floor zone where a transition would be triggered (owned by the connections member)
    //   entry        : where a player appears in Room 1 when returning from that room
    //   targetRoomId : placeholder - to be defined by the connections member
    var DOORS = [
        { id: 'door-left', side: 'left', label: 'Δωμάτιο 2',
            rect: { x: 45, y: 385, w: 30, h: 70 },
            triggerZone: { x: 78, y: 385, w: 60, h: 70 },
            entry: { x: 115, y: 420 }, targetRoomId: 'room-2' },
        { id: 'door-right', side: 'right', label: 'Δωμάτιο 3',
            rect: { x: 885, y: 385, w: 30, h: 70 },
            triggerZone: { x: 822, y: 385, w: 60, h: 70 },
            entry: { x: 845, y: 420 }, targetRoomId: 'room-3' },
        { id: 'door-top', side: 'top', label: 'Τελικό δωμάτιο', legacy: true,
            rect: { x: 430, y: 92, w: 100, h: 50 },
            triggerZone: { x: 430, y: 142, w: 100, h: 50 },
            entry: { x: 480, y: 175 }, targetRoomId: 'final-room' }
    ];

    root.EscapeHubRoom1Layout = {
        playerRadius: PLAYER_RADIUS,
        bounds: BOUNDS,
        spawn: SPAWN,
        layers: LAYERS,
        zones: ZONES,
        furniture: FURNITURE,
        floorDecor: FLOOR_DECOR,
        puzzleSlots: PUZZLE_SLOTS,
        hintSpots: HINT_SPOTS,
        doors: DOORS
    };
})(typeof window !== 'undefined' ? window : globalThis);