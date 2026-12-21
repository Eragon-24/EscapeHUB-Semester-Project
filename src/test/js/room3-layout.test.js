'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const jsDir = path.join(__dirname, '../../main/resources/static/js');

function loadLayout() {
    const sandbox = { window: {} };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room3-layout.js'), 'utf8'), sandbox);
    return sandbox.window.EscapeHubRoom3Layout;
}

const plain = (value) => JSON.parse(JSON.stringify(value));
const layout = loadLayout();
const radius = layout.playerRadius;

function covers(rect, x, y) {
    return x >= rect.x && x <= rect.x + rect.w && y >= rect.y && y <= rect.y + rect.h;
}

function overlap(a, b) {
    return a.x < b.x + b.w && a.x + a.w > b.x && a.y < b.y + b.h && a.y + a.h > b.y;
}

test('all ids in the Room 3 layout are unique', () => {
    const ids = [
        ...layout.zones, ...layout.furniture, ...layout.floorDecor,
        ...layout.puzzleSlots, ...layout.hintSpots, ...layout.doors
    ].map((entry) => entry.id);
    assert.equal(new Set(ids).size, ids.length);
});

test('the floor has the same size as Room 1', () => {
    assert.deepEqual(plain(layout.bounds), { left: 75, top: 95, right: 885, bottom: 570 });
    assert.equal(radius, 18);
});

test('furniture, zones and decoration stay inside the floor', () => {
    const b = layout.bounds;
    [...layout.furniture, ...layout.floorDecor, ...layout.zones.map((zone) => zone.rect)].forEach((item) => {
        assert.ok(item.x >= b.left && item.y >= b.top
            && item.x + item.w <= b.right && item.y + item.h <= b.bottom, 'item outside the floor');
    });
});

test('floor furniture does not overlap and everything is visual-only', () => {
    layout.furniture.forEach((item) => assert.equal(item.collidable, false, `${item.id} must not collide yet`));
    const floorItems = layout.furniture.filter((item) => item.layer !== 'wall');
    floorItems.forEach((a, i) => floorItems.slice(i + 1).forEach((b) => {
        assert.ok(!overlap(a, b), `${a.id} overlaps ${b.id}`);
    }));
});

test('the room title area stays free of furniture', () => {
    const title = { x: 95, y: 105, w: 230, h: 28 };
    layout.furniture.forEach((item) => assert.ok(!overlap(item, title), `${item.id} covers the title`));
});

test('the spawn and every door entry are on the floor and not covered by furniture', () => {
    const b = layout.bounds;
    const points = [layout.spawn, ...layout.doors.map((door) => door.entry)];
    points.forEach((p) => {
        assert.ok(p.x - radius >= b.left && p.x + radius <= b.right
            && p.y - radius >= b.top && p.y + radius <= b.bottom, 'point near the wall');
        layout.furniture.forEach((item) => {
            const grown = { x: item.x - radius, y: item.y - radius, w: item.w + 2 * radius, h: item.h + 2 * radius };
            assert.ok(!covers(grown, p.x, p.y), `${item.id} blocks a spawn/entry point`);
        });
    });
});

test('doors connect Room 3 back to Room 1 and the entry is outside the trigger zone', () => {
    assert.equal(layout.roomId, 'room-3');
    const left = layout.doors.find((door) => door.id === 'door-left');
    assert.equal(left.targetRoomId, 'room-1');
    layout.doors.forEach((door) => {
        assert.ok(!covers(door.triggerZone, door.entry.x, door.entry.y),
            `${door.id} entry would immediately retrigger the door`);
        assert.ok(door.targetRoomId, `${door.id} has no target room`);
    });
    layout.doors.forEach((door) => {
        layout.furniture.forEach((item) => assert.ok(!overlap(item, door.triggerZone),
            `${item.id} covers the ${door.id} trigger zone`));
    });
});

test('puzzle slots and hint spots reference furniture and lie on it', () => {
    const byId = new Map(layout.furniture.map((item) => [item.id, item]));
    [...layout.puzzleSlots, ...layout.hintSpots].forEach((entry) => {
        const item = byId.get(entry.furnitureId);
        assert.ok(item, `${entry.id} -> ${entry.furnitureId} missing`);
        assert.ok(covers(item, entry.anchor.x, entry.anchor.y), `${entry.id} anchor is off its furniture`);
    });
});

test('the layout does not define a puzzle order or lock rules', () => {
    const text = fs.readFileSync(path.join(jsDir, 'room3-layout.js'), 'utf8');
    layout.puzzleSlots.forEach((slot) => {
        assert.deepEqual(Object.keys(slot).sort(), ['anchor', 'furnitureId', 'id', 'note']);
    });
    assert.ok(!/\b(order|sequence|unlock|locked|requires)\s*:/.test(text));
});

test('the skeleton renderer exposes exits, spawn, painters and a full render', () => {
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
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room3-layout.js'), 'utf8'), sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room3-skeleton.js'), 'utf8'), sandbox);
    const room3 = sandbox.window.EscapeHubRoom3;

    assert.deepEqual(plain(room3.getObstacles()), []);
    assert.deepEqual(plain(room3.getExitPoints().map((p) => p.id)), ['door-left']);
    assert.deepEqual(plain(room3.getSpawn()), plain(layout.spawn));

    const painted = [];
    room3.setPainter('generator', (c, item) => {
        painted.push(item.id);
        return true;
    });
    room3.setPainter('door-left', (c, item) => {
        painted.push(item.id);
        return true;
    });
    room3.setPainter('entry-mat', (c, item) => {
        painted.push(item.id);
        return true;
    });
    room3.render(ctx);
    assert.deepEqual(painted.sort(), ['door-left', 'entry-mat', 'generator']);
    assert.ok(calls.includes('fillRect'));
});
