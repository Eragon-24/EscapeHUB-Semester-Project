
/*
 * Room 3 movement preview.
 * Uses the same local player appearance and WASD movement
 * as multiplayer-room.js.
 *
 * Local preview only: multiplayer synchronization,
 * room transitions and backend collision validation
 * are not implemented here.
 */
(function () {
    'use strict';

    var canvas = document.getElementById('room3-canvas');
    var room = window.EscapeHubRoom3;
    var layout = window.EscapeHubRoom3Layout;

    if (!canvas || !room || !layout) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    // Same dimensions and movement step as Room 1.
    var playerRadius = layout.playerRadius || 18;
    var moveStep = 12;

    // Start at Room 3's defined spawn point.
    var connections = window.EscapeHubRoomConnections || null;
    var avatar = window.EscapeHubPlayerAvatar || null;
    var player = room.getSpawn();
    if (connections) {
        var arrived = connections.arrival('room-3', layout.doors, player, canMoveTo,
            window.location.search, playerRadius);
        player = { x: arrived.x, y: arrived.y };
    }
    var facing = 'down';
    var doorTracker = connections ? connections.createDoorTracker(layout.doors, player.x, player.y) : null;
    var leaving = false;

    function drawPlayerAvatar(ctx, x, y) {
        if (avatar) {
            avatar.draw(ctx, x, y, { local: true, facing: facing });
            return;
        }
        // Same shadow as multiplayer-room.js.
        ctx.fillStyle = 'rgba(15, 18, 20, 0.55)';
        ctx.beginPath();
        ctx.ellipse(x, y + 14, 18, 7, 0, 0, Math.PI * 2);
        ctx.fill();

        // Same turquoise player body.
        ctx.fillStyle = '#2a9d8f';
        ctx.beginPath();
        ctx.arc(x, y, playerRadius, 0, Math.PI * 2);
        ctx.fill();

        // Same outline.
        ctx.strokeStyle = '#a8e6cf';
        ctx.lineWidth = 3;
        ctx.stroke();

        // Same player label.
        ctx.fillStyle = '#f4f7f5';
        ctx.font = 'bold 12px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('Εσύ', x, y - 24);
        ctx.textAlign = 'start';
    }

    function render() {
        room.render(context, {
            showSpawn: false,
            drawActors: function (ctx) {
                drawPlayerAvatar(ctx, player.x, player.y);
            }
        });
    }

    function canMoveTo(x, y) {
        var bounds = layout.bounds;

        // Keep the entire player inside the walkable area.
        if (x < bounds.left + playerRadius
            || x > bounds.right - playerRadius
            || y < bounds.top + playerRadius
            || y > bounds.bottom - playerRadius) {
            return false;
        }

        // Reuse the room's obstacle API.
        return room.getObstacles().every(function (obstacle) {
            return !(x + playerRadius > obstacle.minX
                && x - playerRadius < obstacle.maxX
                && y + playerRadius > obstacle.minY
                && y - playerRadius < obstacle.maxY);
        });
    }

    window.addEventListener('keydown', function (event) {
        if (event.target && (
            event.target.tagName === 'INPUT'
            || event.target.tagName === 'TEXTAREA'
        )) {
            return;
        }

        if (leaving) {
            return;
        }
        var key = event.key.toLowerCase();
        var dx = 0;
        var dy = 0;

        // Same WASD / arrow controls as Room 1 and Room 2.
        if (key === 'w' || key === 'arrowup') {
            dy = -moveStep;
        } else if (key === 's' || key === 'arrowdown') {
            dy = moveStep;
        } else if (key === 'a' || key === 'arrowleft') {
            dx = -moveStep;
        } else if (key === 'd' || key === 'arrowright') {
            dx = moveStep;
        } else {
            return;
        }

        event.preventDefault();

        var moved = false;

        if (dx !== 0 && canMoveTo(player.x + dx, player.y)) {
            player.x += dx;
            moved = true;
        }

        if (dy !== 0 && canMoveTo(player.x, player.y + dy)) {
            player.y += dy;
            moved = true;
        }

        if (avatar) {
            facing = avatar.facingFor(dx, dy, facing);
        }
        render();
        if (moved && doorTracker) {
            var door = doorTracker.update(player.x, player.y);
            if (door && connections.destination('room-3', door.id)) {
                leaving = connections.go('room-3', door.id, connections.sessionParam(window.location.search));
            }
        }
    });
    // Expose the complete preview renderer for asynchronous asset loading.
    window.EscapeHubRoom3PreviewRender = render;

    render();
})();
