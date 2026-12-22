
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
    var player = room.getSpawn();

    function drawPlayerAvatar(ctx, x, y) {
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

        var key = event.key.toLowerCase();
        var dx = 0;
        var dy = 0;

        // Same WASD controls as Room 1.
        if (key === 'w') {
            dy = -moveStep;
        } else if (key === 's') {
            dy = moveStep;
        } else if (key === 'a') {
            dx = -moveStep;
        } else if (key === 'd') {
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

        if (moved) {
            render();
        }
    });
    // Expose the complete preview renderer for asynchronous asset loading.
    window.EscapeHubRoom3PreviewRender = render;

    render();
})();
