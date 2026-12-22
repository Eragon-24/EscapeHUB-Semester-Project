/*
 * Room 3 (data hall) - layout data.
 *
 * Layout data only: coordinates, ids and labels. It contains no puzzle logic, no puzzle order,
 * no locks and no room-to-room transition. Room 1 already points to this room through its right
 * door (targetRoomId 'room-3'); the way back is door-left below.
 *
 * Coordinates are canvas pixels (960x640), the same system as room1-layout.js and
 * multiplayer-room.js.
 *   - Layering / sprites: replace the placeholders with EscapeHubRoom3.setPainter(id, fn)
 *     (see room3-skeleton.js) or adjust the rects here. Do not rename ids.
 *   - Connections: use doors[].triggerZone / entry / targetRoomId.
 *
 * All furniture is visual-only (collidable: false). The backend movement validator only knows
 * Room 1, so collision rules for this room must be added together with the connections work.
 */
(function (root) {
    'use strict';

    var PLAYER_RADIUS = 18;

    // Walkable floor area (same size as Room 1, so the movement code can be shared later).
    var BOUNDS = { left: 75, top: 95, right: 885, bottom: 570 };

    // Spawn point = where a player appears after coming through door-left from Room 1.
    var SPAWN = { x: 165, y: 420 };

    // Draw order, back to front. Players are drawn after 'markers'.
    var LAYERS = ['floor', 'floorDecor', 'furniture', 'wall', 'markers', 'actors', 'overlay'];

    // Thematic zones - for discussing puzzle placement and for the debug overlay.
    var ZONES = [
        { id: 'zone-entry', label: 'Είσοδος', rect: { x: 75, y: 340, w: 200, h: 140 } },
        { id: 'zone-servers', label: 'Διακομιστές', rect: { x: 75, y: 135, w: 190, h: 215 } },
        { id: 'zone-archive', label: 'Αρχείο', rect: { x: 320, y: 95, w: 250, h: 70 } },
        { id: 'zone-analysis', label: 'Ανάλυση', rect: { x: 385, y: 255, w: 210, h: 125 } },
        { id: 'zone-vault', label: 'Θησαυροφυλάκιο', rect: { x: 760, y: 95, w: 125, h: 110 } },
        { id: 'zone-control', label: 'Έλεγχος και ρεύμα', rect: { x: 700, y: 320, w: 185, h: 250 } }
    ];

    // style => placeholder colours (see STYLES in room3-skeleton.js).
    var FURNITURE = [
        { id: 'server-rack-1', label: 'Rack Α', collidable: true,
            collisionRect: { x: 100, y: 145, w: 70, h: 82 },
            x: 100, y: 140, w: 70, h: 90, style: 'console' },

        { id: 'server-rack-2', label: 'Rack Β', collidable: true,
            collisionRect: { x: 180, y: 145, w: 70, h: 82 },
            x: 180, y: 140, w: 70, h: 90, style: 'console' },

        { id: 'filing-cabinets', label: 'Αρχειοθήκες', collidable: true,
            collisionRect: { x: 100, y: 260, w: 80, h: 85 },
            x: 100, y: 255, w: 80, h: 90, style: 'metal' },

        { id: 'archive-shelves', label: 'Ράφια αρχείου', collidable: true,
            collisionRect: { x: 330, y: 100, w: 230, h: 80 },
            x: 330, y: 98, w: 230, h: 44, style: 'wood' },

        { id: 'analysis-table', label: 'Τραπέζι ανάλυσης', collidable: true,
            collisionRect: { x: 400, y: 270, w: 180, h: 90 },
            x: 400, y: 270, w: 180, h: 90, style: 'metal' },

        { id: 'data-safe', label: 'Θησαυροφυλάκιο', collidable: true,
            collisionRect: { x: 775, y: 105, w: 100, h: 80 },
            x: 775, y: 100, w: 100, h: 85, style: 'metal' },

        { id: 'terminal-desk', label: 'Γραφείο τερματικού', collidable: true,
            collisionRect: { x: 740, y: 350, w: 120, h: 70 },
            x: 740, y: 330, w: 120, h: 60, style: 'console' },

        { id: 'generator', label: 'Γεννήτρια', collidable: true,
            collisionRect: { x: 745, y: 480, w: 115, h: 70 },
            x: 745, y: 470, w: 115, h: 80, style: 'crate' },

        { id: 'reading-desk', label: 'Γραφείο ανάγνωσης', collidable: true,
            collisionRect: { x: 210, y: 490, w: 150, h: 70 },
            x: 210, y: 480, w: 150, h: 60, style: 'wood' },
        {
            id: 'wall-map',
            label: 'Χάρτης τοίχου',
            collidable: true,
            layer: 'wall',
            collisionRect: { x: 600, y: 95, w: 150, h: 81 },
            x: 600, y: 98, w: 150, h: 20,
            style: 'board'
        },
        {
            id: 'projector-screen',
            label: 'Οθόνη προβολής',
            collidable: true,
            layer: 'wall',
            collisionRect: { x: 400, y: 548, w: 280, h: 22 },
            x: 400, y: 548, w: 280, h: 20,
            style: 'board'
        }
    ];

    // Floor decoration (no collisions).
    var FLOOR_DECOR = [
        { id: 'entry-mat', kind: 'mat', x: 140, y: 395, w: 90, h: 50 },
        { id: 'analysis-frame', kind: 'hazard', x: 395, y: 265, w: 190, h: 100 }
    ];

    // Puzzle slots - CANDIDATE positions only. Which slots are used, what they contain and in which
    // order (if any) they are chained is decided by the team; nothing here encodes an order.
    var PUZZLE_SLOTS = [
        { id: 'slot-terminal', furnitureId: 'terminal-desk', anchor: { x: 800, y: 342 },
            note: 'Candidate: code / login on the terminal.' },
        { id: 'slot-safe', furnitureId: 'data-safe', anchor: { x: 825, y: 118 },
            note: 'Candidate: combination of the data safe.' },
        { id: 'slot-analysis', furnitureId: 'analysis-table', anchor: { x: 490, y: 285 },
            note: 'Candidate: assemble or compare documents.' },
        { id: 'slot-server', furnitureId: 'server-rack-2', anchor: { x: 215, y: 155 },
            note: 'Candidate: restore a server / power sequence.' },
        { id: 'slot-map', furnitureId: 'wall-map', anchor: { x: 738, y: 108 },
            note: 'Candidate: map symbols / locations.' }
    ];

    // Points of interest that can hold hints. The hint text is not defined here; it belongs to the
    // content/backend side. The notes are ideas for hints that help in other rooms.
    var HINT_SPOTS = [
        { id: 'hint-reading-desk', furnitureId: 'reading-desk', anchor: { x: 285, y: 495 },
            note: 'Idea: a page with symbols that also appear on the Room 1 poster.' },
        { id: 'hint-filing', furnitureId: 'filing-cabinets', anchor: { x: 140, y: 270 },
            note: 'Idea: a record with a number the Room 1 power console could use.' },
        { id: 'hint-shelves', furnitureId: 'archive-shelves', anchor: { x: 546, y: 112 },
            note: 'Idea: a book that names the order of the Room 2 items.' },
        { id: 'hint-projector', furnitureId: 'projector-screen', anchor: { x: 666, y: 558 },
            note: 'Idea: a projected diagram of the final room door.' },
        { id: 'hint-generator', furnitureId: 'generator', anchor: { x: 800, y: 485 },
            note: 'Idea: a plate that explains the power of the final room.' }
    ];

    // Doors to other rooms. Visual anchors ONLY - no lock and no transition.
    //   rect         : visual door frame (inside the wall thickness)
    //   triggerZone  : floor zone where a transition would be triggered (owned by the connections member)
    //   entry        : where a player appears in Room 3 when arriving through this door
    //   targetRoomId : room reached through the door (Room 1 -> door-right -> 'room-3')
    var DOORS = [
        { id: 'door-left', side: 'left', label: 'Δωμάτιο 1',
            rect: { x: 45, y: 385, w: 30, h: 70 },
            triggerZone: { x: 78, y: 385, w: 60, h: 70 },
            entry: { x: 165, y: 420 }, targetRoomId: 'room-1' }
    ];

    root.EscapeHubRoom3Layout = {
        roomId: 'room-3',
        title: 'ΑΙΘΟΥΣΑ ΔΕΔΟΜΕΝΩΝ',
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
