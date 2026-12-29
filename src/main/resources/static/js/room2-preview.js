/*
 * Room 2 movement preview.
 * Uses the same local player appearance and WASD / Arrow movement as Room 1 & Room 3.
 * Open /room2-preview.html or /room2-preview.html?room2Debug=1.
 *
 * Local preview only: multiplayer synchronization, room transitions and
 * backend collision validation belong to the connections module.
 */
(function () {
    'use strict';

    var canvas = document.getElementById('room2-canvas');
    var room = window.EscapeHubRoom2;
    var layout = window.EscapeHubRoom2Layout;

    if (!canvas || !room || !layout) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    var playerRadius = layout.playerRadius || 18;
    var moveStep = 12;
    var player = room.getSpawn();

    function drawPlayerAvatar(ctx, x, y) {
        ctx.fillStyle = 'rgba(15, 18, 20, 0.55)';
        ctx.beginPath();
        ctx.ellipse(x, y + 14, 18, 7, 0, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = '#2a9d8f';
        ctx.beginPath();
        ctx.arc(x, y, playerRadius, 0, Math.PI * 2);
        ctx.fill();

        ctx.strokeStyle = '#a8e6cf';
        ctx.lineWidth = 3;
        ctx.stroke();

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
        if (x < bounds.left + playerRadius
            || x > bounds.right - playerRadius
            || y < bounds.top + playerRadius
            || y > bounds.bottom - playerRadius) {
            return false;
        }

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

        if (moved) {
            render();
        }
    });

    window.EscapeHubRoom2PreviewRender = render;
    render();
})();