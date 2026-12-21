'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const jsDir = path.join(__dirname, '../../main/resources/static/js');
const validatorPath = path.join(
    __dirname,
    '../../main/java/com/escapehub/gameplay/domain/movement/RoomMovementValidator.java'
);

function loadLayout() {
    const sandbox = { window: {} };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room1-layout.js'), 'utf8'), sandbox);
    return sandbox.window.EscapeHubRoom1Layout;
}

// Objects from the vm context have different prototypes; convert them to plain objects before comparing.
const plain = (value) => JSON.parse(JSON.stringify(value));

const layout = loadLayout();
const radius = layout.playerRadius;

function toBox(rect) {
    return { minX: rect.x, minY: rect.y, maxX: rect.x + rect.w, maxY: rect.y + rect.h };
}

function intersectsCircle(box, x, y) {
    return x + radius > box.minX && x - radius < box.maxX
        && y + radius > box.minY && y - radius < box.maxY;
}

const obstacles = [
    ...layout.furniture.filter((item) => item.collidable).map(toBox),
    ...layout.doors.filter((door) => door.legacy).map((door) => toBox(door.rect))
];

function walkable(x, y) {
    const b = layout.bounds;
    if (x < b.left + radius || x > b.right - radius || y < b.top + radius || y > b.bottom - radius) {
        return false;
    }
    return obstacles.every((box) => !intersectsCircle(box, x, y));
}

test('all ids in the Room 1 layout are unique', () => {
    const ids = [
        ...layout.zones, ...layout.furniture, ...layout.floorDecor,
        ...layout.puzzleSlots, ...layout.hintSpots, ...layout.doors
    ].map((entry) => entry.id);
    assert.equal(new Set(ids).size, ids.length);
});

test('solid floor-level furniture is marked collidable', () => {
    const ids = layout.furniture
        .filter((item) => item.collidable)
        .map((item) => item.id)
        .sort();

    assert.deepEqual(plain(ids), [
        'chem-shelf',
        'chest',
        'crates',
        'fume-hood',
        'lab-bench',
        'lab-table',
        'old-computer',
        'power-console'
    ]);

    assert.equal(
        layout.furniture.find((item) => item.id === 'notebook').collidable,
        false
    );
});

test('furniture stays inside the room floor', () => {
    const b = layout.bounds;
    layout.furniture.forEach((item) => {
        assert.ok(item.x >= b.left - 1 && item.y >= b.top - 1
            && item.x + item.w <= b.right + 1 && item.y + item.h <= b.bottom + 1,
        `${item.id} is outside the floor`);
    });
});

test('all layout obstacles match the backend RoomMovementValidator', () => {
    const source = fs.readFileSync(validatorPath, 'utf8');
    const backend = [...source.matchAll(/new MovementObstacle\((\d+),\s*(\d+),\s*(\d+),\s*(\d+)\)/g)]
        .map((m) => ({ minX: +m[1], minY: +m[2], maxX: +m[3], maxY: +m[4] }));
    assert.equal(backend.length, 9, 'RoomMovementValidator obstacles changed; update room1-layout.js');

    const key = (box) => `${box.minX},${box.minY},${box.maxX},${box.maxY}`;
    assert.deepEqual(obstacles.map(key).sort(), backend.map(key).sort());

    const num = (name) => +source.match(new RegExp(`${name}\\s*=\\s*(\\d+)`))[1];
    assert.deepEqual(plain(layout.bounds), {
        left: num('ROOM_LEFT'), top: num('ROOM_TOP'),
        right: num('ROOM_RIGHT'), bottom: num('ROOM_BOTTOM')
    });
    assert.equal(radius, num('PLAYER_RADIUS'));
});

test('spawn and door entry points are walkable', () => {
    assert.ok(walkable(layout.spawn.x, layout.spawn.y), 'spawn is blocked');
    layout.doors.forEach((door) => {
        assert.ok(walkable(door.entry.x, door.entry.y), `${door.id} entry is blocked`);
    });
});

test('every door entry is reachable from the spawn (no blocked corridors)', () => {
    const step = 6;
    const key = (x, y) => `${x},${y}`;
    const seen = new Set([key(layout.spawn.x, layout.spawn.y)]);
    const queue = [[layout.spawn.x, layout.spawn.y]];
    while (queue.length > 0) {
        const [x, y] = queue.shift();
        [[step, 0], [-step, 0], [0, step], [0, -step]].forEach(([dx, dy]) => {
            const nx = x + dx;
            const ny = y + dy;
            if (!seen.has(key(nx, ny)) && walkable(nx, ny)) {
                seen.add(key(nx, ny));
                queue.push([nx, ny]);
            }
        });
    }
    layout.doors.forEach((door) => {
        const reachable = [...seen].some((entry) => {
            const [x, y] = entry.split(',').map(Number);
            return Math.hypot(x - door.entry.x, y - door.entry.y) <= step;
        });
        assert.ok(reachable, `${door.id} entry cannot be reached from the spawn`);
    });
});

test('puzzle slots and hint spots reference existing furniture', () => {
    const furnitureIds = new Set(layout.furniture.map((item) => item.id));
    [...layout.puzzleSlots, ...layout.hintSpots].forEach((entry) => {
        assert.ok(furnitureIds.has(entry.furnitureId), `${entry.id} -> ${entry.furnitureId} missing`);
    });
});

test('the skeleton renderer exposes backend-aligned obstacles and painters for legacy objects', () => {
    const calls = [];
    const ctx = new Proxy({}, {
        get: (target, prop) => {
            if (prop === 'measureText') {
                return () => ({ width: 10 });
            }
            return typeof target[prop] === 'undefined' ? () => calls.push(String(prop)) : target[prop];
        },
        set: (target, prop, value) => {
            target[prop] = value;
            return true;
        }
    });
    const sandbox = { window: { location: { search: '' } }, URLSearchParams };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room1-layout.js'), 'utf8'), sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room1-skeleton.js'), 'utf8'), sandbox);
    const room1 = sandbox.window.EscapeHubRoom1;

    assert.deepEqual(plain(room1.getObstacles()), plain(obstacles));
    assert.deepEqual(plain(room1.getExitPoints().map((p) => p.id)), ['door-left', 'door-right', 'door-top']);
    assert.deepEqual(plain(room1.getSpawn()), plain(layout.spawn));
    assert.equal(layout.doors.find((door) => door.id === 'door-top').label, 'Τελικό δωμάτιο');

    const painted = [];
    const fallbacks = [];
    ['lab-bench', 'notebook', 'chest', 'door-top'].forEach((id) => {
        room1.setPainter(id, (c, item) => {
            painted.push(item.id);
            return true;
        });
        assert.equal(room1.drawLegacyObject(ctx, id, () => fallbacks.push(id)), true);
    });
    assert.deepEqual(painted, ['lab-bench', 'notebook', 'chest', 'door-top']);
    assert.deepEqual(fallbacks, []);

    room1.setPainter('lab-bench', () => false);
    room1.drawLegacyObject(ctx, 'lab-bench', () => fallbacks.push('lab-bench'));
    assert.deepEqual(fallbacks, ['lab-bench']);

    painted.length = 0;
    room1.setPainter('crates', (c, item) => {
        painted.push(item.id);
        return true;
    });
    room1.drawFurnitureLayer(ctx);
    assert.deepEqual(painted, ['crates']);

    const legacyDraws = [];
    const legacyPainters = {
        'lab-bench': () => legacyDraws.push('lab-bench'),
        'notebook': () => legacyDraws.push('notebook'),
        'chest': () => legacyDraws.push('chest')
    };
    const depthItems = room1.getDepthItems(legacyPainters);
    const expectedDepths = new Map();
    layout.furniture.filter((item) => item.layer !== 'wall' && item.layer !== 'foreground')
        .forEach((item) => {
            const groupId = item.depthGroup || item.id;
            const depth = item.y + item.h;
            expectedDepths.set(groupId, Math.max(expectedDepths.get(groupId) || -Infinity, depth));
        });
    assert.deepEqual(
        plain(depthItems.map((item) => ({ id: item.id, depth: item.depth }))),
        plain(Array.from(expectedDepths, ([id, depth]) => ({ id, depth })))
    );
    const benchGroup = depthItems.find((item) => item.id === 'lab-bench');
    assert.ok(benchGroup);
    assert.equal(benchGroup.depth, 290);
    assert.equal(depthItems.some((item) => item.id === 'notebook'), false);
    benchGroup.draw(ctx);
    assert.deepEqual(legacyDraws, ['lab-bench', 'notebook']);
    const chestGroup = depthItems.find((item) => item.id === 'chest');
    assert.ok(chestGroup);
    assert.equal(chestGroup.depth, 305);
    chestGroup.draw(ctx);
    assert.deepEqual(legacyDraws, ['lab-bench', 'notebook', 'chest']);
    painted.length = 0;
    const crateDepthItem = depthItems.find((item) => item.id === 'crates');
    assert.ok(crateDepthItem);
    crateDepthItem.draw(ctx);
    assert.deepEqual(painted, ['crates']);

    const foregroundCalls = [];
    room1.drawForegroundLayer({
        fillRect() {
            foregroundCalls.push('foreground');
        }
    });
    assert.deepEqual(foregroundCalls, []);
});