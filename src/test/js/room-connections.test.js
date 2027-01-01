'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const jsDir = path.join(__dirname, '../../main/resources/static/js');

function load(file, globalName, extra) {
    const sandbox = { window: {}, URLSearchParams, ...extra };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, file), 'utf8'), sandbox);
    return sandbox.window[globalName];
}

const connections = load('room-connections.js', 'EscapeHubRoomConnections');
const layouts = {
    'room-1': load('room1-layout.js', 'EscapeHubRoom1Layout'),
    'room-2': load('room2-layout.js', 'EscapeHubRoom2Layout'),
    'room-3': load('room3-layout.js', 'EscapeHubRoom3Layout')
};

function box(rect) {
    return { minX: rect.x, minY: rect.y, maxX: rect.x + rect.w, maxY: rect.y + rect.h };
}

/** The walkability rule of the room pages: inside the floor and clear of every collidable object. */
function walkableIn(roomId) {
    const layout = layouts[roomId];
    const r = layout.playerRadius;
    const obstacles = [
        ...layout.furniture.filter((item) => item.collidable).map((item) => box(item.collisionRect || item)),
        ...layout.doors.filter((door) => door.legacy).map((door) => box(door.rect))
    ];
    return (x, y) => {
        const b = layout.bounds;
        if (x < b.left + r || x > b.right - r || y < b.top + r || y > b.bottom - r) {
            return false;
        }
        return obstacles.every((o) => !(x + r > o.minX && x - r < o.maxX && y + r > o.minY && y - r < o.maxY));
    };
}

function inside(rect, x, y) {
    return x >= rect.x && x <= rect.x + rect.w && y >= rect.y && y <= rect.y + rect.h;
}

function doorOf(roomId, doorId) {
    return layouts[roomId].doors.find((door) => door.id === doorId);
}

const twoWayLinks = connections.links.filter((link) => !link.oneWay);

test('every connected door exists in its room layout and points to the agreed room', () => {
    connections.links.forEach((link) => {
        const door = doorOf(link.a.room, link.a.door);
        assert.ok(door, `${link.a.room} has no ${link.a.door}`);
        assert.equal(door.targetRoomId, link.b.room, `${link.a.room}/${link.a.door} leads elsewhere in its layout`);
        if (!link.oneWay) {
            const back = doorOf(link.b.room, link.b.door);
            assert.ok(back, `${link.b.room} has no ${link.b.door}`);
            assert.equal(back.targetRoomId, link.a.room);
        }
    });
});

test('Room 1 leads to Room 2, Room 3 and the final room, and Room 2 and 3 lead back to Room 1', () => {
    assert.deepEqual({ ...connections.destination('room-1', 'door-left') }, { room: 'room-2', door: 'door-right' });
    assert.deepEqual({ ...connections.destination('room-1', 'door-right') }, { room: 'room-3', door: 'door-left' });
    assert.equal(connections.destination('room-1', 'door-top').room, 'final-room');
    assert.deepEqual({ ...connections.destination('room-2', 'door-right') }, { room: 'room-1', door: 'door-left' });
    assert.deepEqual({ ...connections.destination('room-3', 'door-left') }, { room: 'room-1', door: 'door-right' });
    assert.equal(connections.destination('final-room', null), null, 'the final room owns its own exits');
    assert.equal(connections.destination('room-2', 'no-such-door'), null);
});

test('every room of a link has a page', () => {
    connections.links.forEach((link) => {
        assert.ok(connections.rooms[link.a.room].page.startsWith('/'));
        assert.ok(connections.rooms[link.b.room].page.startsWith('/'));
    });
});

test('arriving through a door puts the player on walkable floor, clear of that door, in the right room', () => {
    twoWayLinks.flatMap((link) => [[link.a, link.b], [link.b, link.a]]).forEach(([from, to]) => {
        const layout = layouts[to.room];
        const search = '?session=ABC123&from=' + from.room + '&door=' + from.door;
        const point = connections.arrival(to.room, layout.doors, layout.spawn, walkableIn(to.room), search,
            layout.playerRadius);

        assert.equal(point.from, from.room, `${from.room} -> ${to.room} fell back to the spawn`);
        assert.equal(point.door, to.door);
        assert.ok(walkableIn(to.room)(point.x, point.y), `${to.room} arrival is not walkable`);
        layout.doors.forEach((door) => {
            assert.ok(!inside(door.triggerZone, point.x, point.y),
                `${from.room} -> ${to.room}: arrival is inside ${door.id} and would bounce back`);
        });
        const entry = doorOf(to.room, to.door).entry;
        assert.ok(Math.hypot(point.x - entry.x, point.y - entry.y) < 80, 'the player arrives next to the door');
    });
});

test('arriving without a known door, or with tampered parameters, uses the spawn', () => {
    const layout = layouts['room-2'];
    const walk = walkableIn('room-2');
    [
        '',
        '?session=ABC123',
        '?from=room-1',
        '?from=room-3&door=door-left',
        '?from=room-1&door=door-right',
        '?from=room-1&door=../../evil',
        '?from=final-room&door=door-top'
    ].forEach((search) => {
        const point = connections.arrival('room-2', layout.doors, layout.spawn, walk, search, layout.playerRadius);
        assert.deepEqual({ x: point.x, y: point.y }, { x: layout.spawn.x, y: layout.spawn.y }, search);
        assert.equal(point.from, null, search);
    });
});

test('a door fires only when the player steps into its zone, not on arrival inside it', () => {
    const doors = layouts['room-1'].doors;
    const left = doorOf('room-1', 'door-left');
    const zone = left.triggerZone;
    const tracker = connections.createDoorTracker(doors, zone.x + 10, zone.y + 10);

    assert.equal(tracker.update(zone.x + 20, zone.y + 10), null, 'standing in the zone after arriving');
    assert.equal(tracker.update(zone.x + zone.w + 40, zone.y + 10), null, 'leaving the zone');
    assert.equal(tracker.update(zone.x + 20, zone.y + 10).id, 'door-left', 'stepping in again');
    assert.equal(tracker.update(zone.x + 25, zone.y + 10), null, 'it fires once');
});

test('the URL of the next room carries the session and where the player came from', () => {
    assert.equal(connections.urlFor('room-1', 'door-left', 'ABC123'),
        '/room2-preview.html?session=ABC123&from=room-1&door=door-left');
    assert.equal(connections.urlFor('room-2', 'door-right', null),
        '/multiplayer-room?from=room-2&door=door-right');
    assert.equal(connections.urlFor('room-1', 'door-top', 'ABC123'),
        '/final-room?session=ABC123&from=room-1&door=door-top');
    assert.equal(connections.urlFor('room-1', 'no-such-door', 'ABC123'), null);
});

test('only a valid six-character session code is passed on', () => {
    assert.equal(connections.sessionParam('?session=abc123'), 'ABC123');
    assert.equal(connections.sessionParam('?session=ABC'), null);
    assert.equal(connections.sessionParam('?session=ABC12%26x'), null);
    assert.equal(connections.sessionParam(''), null);
});

test('arrival announces only rooms of the mission configuration', async () => {
    const calls = [];
    const fetch = (url, options) => {
        calls.push({ url, body: JSON.parse(options.body) });
        return Promise.resolve({ ok: true });
    };
    const withoutFetch = load('room-connections.js', 'EscapeHubRoomConnections');
    const sandbox = { window: { fetch, document: { querySelector: () => null } }, URLSearchParams };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'room-connections.js'), 'utf8'), sandbox);
    const live = sandbox.window.EscapeHubRoomConnections;

    assert.equal(await live.announceArrival('room-1', 'ABC123'), true);
    assert.equal(await live.announceArrival('room-3', 'ABC123'), false);
    assert.equal(await live.announceArrival('room-1', null), false);
    assert.deepEqual(calls.map((call) => [call.url, call.body.roomId]),
        [['/game-sessions/ABC123/game/room', 'abandoned-laboratory']]);
    assert.equal(await withoutFetch.announceArrival('room-1', 'ABC123'), false, 'no fetch, no request');
});
