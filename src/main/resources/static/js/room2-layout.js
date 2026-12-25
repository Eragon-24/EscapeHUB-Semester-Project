/*
 * Room 2 (Specimen & Archive Lab - Exploration Branch A) - layout data.
 *
 * Layout data only: coordinates, ids and labels. Contains no puzzle logic,
 * no puzzle order, no locks and no room-to-room transition code.
 * Room 1 points to this room through its left door (targetRoomId 'room-2');
 * the way back to Room 1 is door-right below.
 *
 * Coordinates are canvas pixels (960x640), matching room1-layout.js and room3-layout.js:
 *   - Layering / sprites: replace placeholders with EscapeHubRoom2.setPainter(id, fn)
 *     or provide window.EscapeHubRoom2EnvironmentArt ({ drawBackground, drawFloor }).
 *   - Connections: use doors[].triggerZone / entry / targetRoomId.
 */
(function (root) {
    'use strict';

    var PLAYER_RADIUS = 18;

    // Walkable floor area (exact same dimensions as Room 1 and Room 3).
    var BOUNDS = { left: 75, top: 95, right: 885, bottom: 570 };

    // Spawn point = where a player appears after entering through door-right from Room 1.
    var SPAWN = { x: 795, y: 420 };

    // Draw order, back to front. Players are drawn in 'actors' (or depth-sorted via getDepthItems).
    var LAYERS = ['floor', 'floorDecor', 'furniture', 'wall', 'markers', 'actors', 'overlay'];

    // Thematic zones - for puzzle/clue organization and debug overlay (?room2Debug=1).
    var ZONES = [
        { id: 'zone-entry', label: 'Είσοδος', rect: { x: 690, y: 345, w: 195, h: 145 } },
        { id: 'zone-specimens', label: 'Θάλαμος δειγμάτων', rect: { x: 75, y: 145, w: 225, h: 215 } },
        { id: 'zone-archives', label: 'Αρχείο πειραμάτων', rect: { x: 340, y: 95, w: 290, h: 95 } },
        { id: 'zone-workbench', label: 'Πάγκος αποκωδικοποίησης', rect: { x: 340, y: 250, w: 250, h: 140 } },
        { id: 'zone-containment', label: 'Κονσόλα περιορισμού', rect: { x: 650, y: 95, w: 235, h: 170 } },
        { id: 'zone-storage', label: 'Αποθήκη στοιχείων', rect: { x: 75, y: 425, w: 575, h: 145 } }
    ];

    // Solid furniture with explicit collisionRect (compatible with Room 1 & Room 3 collision API).
    var FURNITURE = [
        {
            id: 'specimen-tank-1',
            label: 'Δεξαμενή Α',
            collidable: true,
            collisionRect: { x: 95, y: 165, w: 80, h: 75 },
            x: 95, y: 165, w: 80, h: 75,
            style: 'glass'
        },
        {
            id: 'specimen-tank-2',
            label: 'Δεξαμενή Β',
            collidable: true,
            collisionRect: { x: 195, y: 165, w: 80, h: 75 },
            x: 195, y: 165, w: 80, h: 75,
            style: 'glass'
        },
        {
            id: 'chemical-cabinet',
            label: 'Ντουλάπι στοιχείων',
            collidable: true,
            collisionRect: { x: 95, y: 280, w: 90, h: 80 },
            x: 95, y: 280, w: 90, h: 80,
            style: 'metal'
        },
        {
            id: 'archive-desk',
            label: 'Γραφείο αρχείου',
            collidable: true,
            collisionRect: { x: 360, y: 105, w: 220, h: 65 },
            x: 360, y: 105, w: 220, h: 65,
            style: 'wood'
        },
        {
            id: 'containment-console',
            label: 'Κονσόλα περιορισμού',
            collidable: true,
            collisionRect: { x: 685, y: 110, w: 165, h: 80 },
            x: 685, y: 110, w: 165, h: 80,
            style: 'console'
        },
        {
            id: 'cipher-workbench',
            label: 'Πάγκος αποκωδικοποίησης',
            collidable: true,
            collisionRect: { x: 365, y: 270, w: 200, h: 95 },
            x: 365, y: 270, w: 200, h: 95,
            style: 'wood'
        },
        {
            id: 'microscope-station',
            label: 'Σταθμός μικροσκοπίου',
            collidable: true,
            collisionRect: { x: 110, y: 455, w: 145, h: 75 },
            x: 110, y: 455, w: 145, h: 75,
            style: 'metal'
        },
        {
            id: 'breaker-panel',
            label: 'Πίνακας συμβόλων',
            collidable: true,
            collisionRect: { x: 345, y: 465, w: 165, h: 65 },
            x: 345, y: 465, w: 165, h: 65,
            style: 'console'
        },
        {
            id: 'specimen-crates',
            label: 'Κιβώτια δειγμάτων',
            collidable: true,
            collisionRect: { x: 585, y: 475, w: 115, h: 70 },
            x: 585, y: 475, w: 115, h: 70,
            style: 'crate'
        },
        // --- wall-mounted boards ---
        {
            id: 'symbol-board',
            label: 'Πίνακας σημειώσεων',
            collidable: true,
            layer: 'wall',
            collisionRect: { x: 77, y: 375, w: 22, h: 65 },
            x: 77, y: 375, w: 22, h: 65,
            style: 'board'
        },
        {
            id: 'status-monitor',
            label: 'Οθόνη καταγραφής',
            collidable: true,
            layer: 'wall',
            collisionRect: { x: 725, y: 548, w: 140, h: 20 },
            x: 725, y: 548, w: 140, h: 20,
            style: 'board'
        }
    ];

    // Floor decoration (non-blocking).
    var FLOOR_DECOR = [
        { id: 'entry-mat', kind: 'mat', x: 750, y: 395, w: 90, h: 50 },
        { id: 'workbench-hazard-frame', kind: 'hazard', x: 355, y: 260, w: 220, h: 115 }
    ];

    // Candidate puzzle slots for Room 2 (implementation belongs to the Room 2 puzzles PR).
    var PUZZLE_SLOTS = [
        {
            id: 'slot-containment',
            furnitureId: 'containment-console',
            anchor: { x: 768, y: 126 },
            note: 'Candidate Room 2 puzzle - stabilize containment chamber parameters.'
        },
        {
            id: 'slot-cipher',
            furnitureId: 'cipher-workbench',
            anchor: { x: 465, y: 286 },
            note: 'Candidate Room 2 puzzle - decode laboratory specimen log.'
        },
        {
            id: 'slot-microscope',
            furnitureId: 'microscope-station',
            anchor: { x: 182, y: 472 },
            note: 'Candidate Room 2 puzzle - verify biological sample record.'
        }
    ];

    // Hint spots: includes the 4 cross-room clues for Room 1 plus a cross-room hint for Room 3.
    var HINT_SPOTS = [
        {
            id: 'hint-elements',
            furnitureId: 'chemical-cabinet',
            anchor: { x: 140, y: 296 },
            note: 'Room 1 clue (element-sequence) - Hydrogen -> Carbon -> Nitrogen -> Oxygen.'
        },
        {
            id: 'hint-historical',
            furnitureId: 'archive-desk',
            anchor: { x: 470, y: 120 },
            note: 'Room 1 clue (historical-images) - telescope, Newcomen engine, Difference Engine, ENIAC.'
        },
        {
            id: 'hint-switches',
            furnitureId: 'breaker-panel',
            anchor: { x: 428, y: 482 },
            note: 'Room 1 clue (switch-sequence) - Sun -> Star -> Moon -> Lightning (1, 2, 3, 4 legend).'
        },
        {
            id: 'hint-caesar',
            furnitureId: 'symbol-board',
            anchor: { x: 88, y: 392 },
            note: 'Room 1 clue (caesar-secret) - ciphertext VHFUHW with Caesar shift 3 letters backward.'
        },
        {
            id: 'hint-room3-link',
            furnitureId: 'specimen-crates',
            anchor: { x: 642, y: 492 },
            note: 'Cross-room hint for Room 3 - crate manifest referencing Data Hall archive shelves.'
        }
    ];

    // Door back to Room 1 (Room 1 door-left -> room-2; Room 2 door-right -> room-1).
    var DOORS = [
        {
            id: 'door-right',
            side: 'right',
            label: 'Δωμάτιο 1',
            rect: { x: 885, y: 385, w: 30, h: 70 },
            triggerZone: { x: 822, y: 385, w: 60, h: 70 },
            entry: { x: 795, y: 420 },
            targetRoomId: 'room-1'
        }
    ];

    root.EscapeHubRoom2Layout = {
        roomId: 'room-2',
        title: 'ΘΑΛΑΜΟΣ ΠΕΙΡΑΜΑΤΩΝ',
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