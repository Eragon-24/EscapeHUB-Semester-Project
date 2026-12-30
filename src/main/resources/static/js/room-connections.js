/*
 * One navigation rule for every room: which door leads where, and where a player appears on arrival.
 *
 * Rooms keep owning their own layout (doors with rect, triggerZone and entry in roomN-layout.js).
 * This file only owns the agreed connections between those doors, so no room needs its own
 * navigation code. See docs/gameplay/ROOM-CONNECTIONS-AND-PLAYER-MODELS.md.
 *
 * Layout of the mission:
 *
 *                 [ Final Room ]
 *                       |  door-top
 *   [ Room 2 ] ---- [ Room 1 ] ---- [ Room 3 ]
 *     door-right    door-left  door-right    door-left
 */
(function (root) {
    'use strict';

    /*
     * page          : the page that shows the room
     * backendRoomId : the room id of the mission configuration, set as the shared current room on arrival;
     *                 null while the room is not part of the mission configuration yet
     */
    var ROOMS = {
        'room-1': { page: '/multiplayer-room', backendRoomId: 'abandoned-laboratory' },
        'room-2': { page: '/room2-preview.html', backendRoomId: 'room-2' },
        'room-3': { page: '/room3-preview.html', backendRoomId: null },
        'final-room': { page: '/final-room', backendRoomId: null }
    };

    /*
     * Every pair of doors that are connected. A link works in both directions, unless oneWay is set
     * (the final room has its own exits, owned by the final room).
     */
    var LINKS = [
        { a: { room: 'room-1', door: 'door-left' }, b: { room: 'room-2', door: 'door-right' } },
        { a: { room: 'room-1', door: 'door-right' }, b: { room: 'room-3', door: 'door-left' } },
        { a: { room: 'room-1', door: 'door-top' }, b: { room: 'final-room', door: null }, oneWay: true }
    ];

    // Extra distance between an arrival point and the trigger zone of its door.
    var ARRIVAL_MARGIN = 4;
    var MAX_NUDGE_STEPS = 40;
    var NUDGE_STEP = 6;

    function contains(rect, x, y) {
        return !!rect && x >= rect.x && x <= rect.x + rect.w && y >= rect.y && y <= rect.y + rect.h;
    }

    /** Where a door in roomId leads: { room, door } of the other side, or null. */
    function destination(roomId, doorId) {
        for (var i = 0; i < LINKS.length; i++) {
            var link = LINKS[i];
            if (link.a.room === roomId && link.a.door === doorId) {
                return { room: link.b.room, door: link.b.door };
            }
            if (!link.oneWay && link.b.room === roomId && link.b.door === doorId) {
                return { room: link.a.room, door: link.a.door };
            }
        }
        return null;
    }

    /** The door of `doors` whose trigger zone contains the point, or null. */
    function doorAt(doors, x, y) {
        var list = doors || [];
        for (var i = 0; i < list.length; i++) {
            if (contains(list[i].triggerZone, x, y)) {
                return list[i];
            }
        }
        return null;
    }

    /**
     * Fires a door only when the player steps INTO its trigger zone. A player who arrives inside a zone,
     * or keeps standing in it, does not bounce back; they must leave the zone and step in again.
     */
    function createDoorTracker(doors, startX, startY) {
        var current = doorAt(doors, startX, startY);
        return {
            update: function (x, y) {
                var door = doorAt(doors, x, y);
                var entered = door && door !== current ? door : null;
                current = door;
                return entered;
            }
        };
    }

    function sessionParam(search) {
        var params = new URLSearchParams(search || '');
        var code = (params.get('session') || '').trim().toUpperCase();
        return /^[A-Z0-9]{6}$/.test(code) ? code : null;
    }

    /** The URL of the room behind doorId, carrying where the player came from and the session code. */
    function urlFor(fromRoomId, doorId, sessionCode) {
        var target = destination(fromRoomId, doorId);
        if (!target || !ROOMS[target.room]) {
            return null;
        }
        var params = new URLSearchParams();
        if (sessionCode) {
            params.set('session', sessionCode);
        }
        params.set('from', fromRoomId);
        params.set('door', doorId);
        return ROOMS[target.room].page + '?' + params.toString();
    }

    function inward(side) {
        if (side === 'left') return { x: 1, y: 0 };
        if (side === 'right') return { x: -1, y: 0 };
        if (side === 'top') return { x: 0, y: 1 };
        return { x: 0, y: -1 };
    }

    function clearOfZone(door, x, y, radius) {
        var zone = door.triggerZone;
        if (!zone) {
            return true;
        }
        var grown = {
            x: zone.x - radius - ARRIVAL_MARGIN,
            y: zone.y - radius - ARRIVAL_MARGIN,
            w: zone.w + 2 * (radius + ARRIVAL_MARGIN),
            h: zone.h + 2 * (radius + ARRIVAL_MARGIN)
        };
        // Only the depth into the room matters; the zone is crossed sideways by walking along the wall.
        if (door.side === 'left') return x > grown.x + grown.w || !contains(grown, x, y);
        if (door.side === 'right') return x < grown.x || !contains(grown, x, y);
        if (door.side === 'top') return y > grown.y + grown.h || !contains(grown, x, y);
        return y < grown.y || !contains(grown, x, y);
    }

    /**
     * A safe arrival point next to `door`: its entry, moved into the room until the player is clear of the
     * door's trigger zone and standing on walkable floor. Returns null when no such point is found.
     */
    function safeArrival(door, canStandAt, radius) {
        if (!door || !door.entry) {
            return null;
        }
        var step = inward(door.side);
        var x = door.entry.x;
        var y = door.entry.y;
        for (var i = 0; i <= MAX_NUDGE_STEPS; i++) {
            if (clearOfZone(door, x, y, radius) && canStandAt(x, y)) {
                return { x: x, y: y };
            }
            x += step.x * NUDGE_STEP;
            y += step.y * NUDGE_STEP;
        }
        return null;
    }

    /**
     * Where the player appears when this room page opens.
     *
     * @param roomId this room
     * @param doors this room's doors (layout.doors)
     * @param spawn this room's spawn, used when the player did not come through a known door
     * @param canStandAt function (x, y) -> boolean, the room's own walkability check
     * @param search location.search of the page
     * @param radius player radius
     * @return { x, y, from, door } - from/door are null when the spawn is used
     */
    function arrival(roomId, doors, spawn, canStandAt, search, radius) {
        var params = new URLSearchParams(search || '');
        var fromRoom = params.get('from');
        var fromDoor = params.get('door');
        var r = Number.isFinite(radius) ? radius : 18;
        var fallback = { x: spawn.x, y: spawn.y, from: null, door: null };
        if (!fromRoom || !fromDoor) {
            return fallback;
        }
        var target = destination(fromRoom, fromDoor);
        if (!target || target.room !== roomId || !target.door) {
            return fallback;
        }
        var door = (doors || []).filter(function (d) { return d.id === target.door; })[0];
        var point = safeArrival(door, canStandAt, r);
        if (!point) {
            return fallback;
        }
        return { x: point.x, y: point.y, from: fromRoom, door: target.door };
    }

    function csrfHeaders() {
        var headers = { 'Content-Type': 'application/json' };
        var input = root.document && root.document.querySelector('input[name="_csrf"]');
        if (input && input.value) {
            headers['X-CSRF-TOKEN'] = input.value;
        }
        return headers;
    }

    /**
     * Makes this room the shared current room of the session, so its puzzles are offered.
     * Only rooms that exist in the mission configuration are sent; failures are ignored (another mission,
     * finished game), because the move itself already happened.
     */
    function announceArrival(roomId, sessionCode) {
        var room = ROOMS[roomId];
        if (!room || !room.backendRoomId || !sessionCode || typeof root.fetch !== 'function') {
            return Promise.resolve(false);
        }
        return root.fetch('/game-sessions/' + encodeURIComponent(sessionCode) + '/game/room', {
            method: 'POST',
            credentials: 'same-origin',
            headers: csrfHeaders(),
            body: JSON.stringify({ roomId: room.backendRoomId })
        }).then(function (response) {
            return response.ok;
        }).catch(function () {
            return false;
        });
    }

    /** Leaves for the room behind doorId. Returns false when the door leads nowhere. */
    function go(fromRoomId, doorId, sessionCode) {
        var url = urlFor(fromRoomId, doorId, sessionCode);
        if (!url || !root.location) {
            return false;
        }
        root.location.assign(url);
        return true;
    }

    root.EscapeHubRoomConnections = {
        rooms: ROOMS,
        links: LINKS,
        destination: destination,
        doorAt: doorAt,
        createDoorTracker: createDoorTracker,
        urlFor: urlFor,
        sessionParam: sessionParam,
        safeArrival: safeArrival,
        arrival: arrival,
        announceArrival: announceArrival,
        go: go
    };
})(typeof window !== 'undefined' ? window : globalThis);
