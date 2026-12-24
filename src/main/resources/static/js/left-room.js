(function () {
    'use strict';

    var canvas = document.getElementById('left-room-canvas');
    if (!canvas) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    var ROOM = {
        left: 180,
        top: 140,
        right: 500,
        bottom: 700
    };
    var CORRIDOR = {
        left: ROOM.right,
        top: ROOM.bottom - 120,
        right: 850,
        bottom: ROOM.bottom
    };
    var INTERACTIVE_OBJECT = {
        left: ROOM.left + 25,
        top: ROOM.top + 24,
        right: ROOM.right - 40,
        bottom: ROOM.top + 154
    };
    var PLAYER_RADIUS = 19;
    var MOVE_STEP = 12;
    var isNavigating = false;
    var MAIN_STAR_STORAGE_KEY = 'escapehub.main-room.yellow-star';
    var RIGHT_STAR_STORAGE_KEY = 'escapehub.right-room.yellow-star';
    var inventoryStatus = document.getElementById('inventory-status');
    var player = {
        x: CORRIDOR.right - PLAYER_RADIUS - 12,
        y: (CORRIDOR.top + CORRIDOR.bottom) / 2
    };

    function refreshInventoryStatus() {
        if (!inventoryStatus) {
            return;
        }

        try {
            var collectedItems = [];
            if (window.sessionStorage.getItem(MAIN_STAR_STORAGE_KEY) === 'true') {
                collectedItems.push('Αστέρι κύριου δωματίου');
            }
            if (window.sessionStorage.getItem(RIGHT_STAR_STORAGE_KEY) === 'true') {
                collectedItems.push('Αστέρι δεξιού θαλάμου');
            }
            inventoryStatus.textContent = collectedItems.length > 0
                ? 'Απόθεμα: ' + collectedItems.join(' · ')
                : 'Απόθεμα: Κενό';
        } catch (error) {
            inventoryStatus.textContent = 'Δεν ήταν δυνατή η πρόσβαση στο απόθεμα.';
        }
    }

    function drawFloor() {
        context.fillStyle = '#0c1017';
        context.fillRect(0, 0, canvas.width, canvas.height);

        context.fillStyle = '#30393e';
        context.fillRect(ROOM.left, ROOM.top, ROOM.right - ROOM.left, ROOM.bottom - ROOM.top);
        context.fillRect(
            CORRIDOR.left,
            CORRIDOR.top,
            CORRIDOR.right - CORRIDOR.left,
            CORRIDOR.bottom - CORRIDOR.top
        );

        context.save();
        context.beginPath();
        context.rect(ROOM.left, ROOM.top, ROOM.right - ROOM.left, ROOM.bottom - ROOM.top);
        context.rect(
            CORRIDOR.left,
            CORRIDOR.top,
            CORRIDOR.right - CORRIDOR.left,
            CORRIDOR.bottom - CORRIDOR.top
        );
        context.clip();

        context.strokeStyle = '#3a4448';
        context.lineWidth = 1;
        for (var x = ROOM.left + 20; x < CORRIDOR.right; x += 48) {
            context.beginPath();
            context.moveTo(x, ROOM.top);
            context.lineTo(x, ROOM.bottom);
            context.stroke();
        }
        for (var y = ROOM.top + 18; y < ROOM.bottom; y += 48) {
            context.beginPath();
            context.moveTo(ROOM.left, y);
            context.lineTo(CORRIDOR.right, y);
            context.stroke();
        }
        context.restore();
    }

    function drawWalls() {
        context.strokeStyle = '#69777c';
        context.lineWidth = 6;
        context.lineJoin = 'miter';
        context.beginPath();
        context.moveTo(ROOM.left, ROOM.top);
        context.lineTo(ROOM.right, ROOM.top);
        context.lineTo(ROOM.right, CORRIDOR.top);
        context.lineTo(CORRIDOR.right, CORRIDOR.top);
        context.moveTo(CORRIDOR.right, CORRIDOR.bottom);
        context.lineTo(ROOM.right, CORRIDOR.bottom);
        context.lineTo(ROOM.left, ROOM.bottom);
        context.lineTo(ROOM.left, ROOM.top);
        context.stroke();
    }

    function drawConnectionDoor() {
        var height = CORRIDOR.bottom - CORRIDOR.top;

        context.fillStyle = '#151a1e';
        context.fillRect(CORRIDOR.right - 9, CORRIDOR.top, 18, height);
        context.strokeStyle = '#b1956a';
        context.lineWidth = 3;
        context.strokeRect(CORRIDOR.right - 9, CORRIDOR.top, 18, height);

        context.fillStyle = '#584332';
        context.fillRect(CORRIDOR.right - 5, CORRIDOR.top + 5, 10, height - 10);
        context.strokeStyle = '#c2a16a';
        context.lineWidth = 2;
        context.strokeRect(CORRIDOR.right - 5, CORRIDOR.top + 5, 10, height - 10);

        context.fillStyle = '#e0be62';
        context.beginPath();
        context.arc(CORRIDOR.right - 2, (CORRIDOR.top + CORRIDOR.bottom) / 2, 3, 0, Math.PI * 2);
        context.fill();
    }

    function drawObjectLabel(object, label, fontSize) {
        var objectWidth = object.right - object.left;
        var centerX = (object.left + object.right) / 2;
        var centerY = (object.top + object.bottom) / 2;
        var labelWidth = Math.min(label.length * fontSize * 0.62 + 10, objectWidth - 4);
        var labelHeight = fontSize + 8;

        context.save();
        context.fillStyle = 'rgba(12, 16, 23, 0.82)';
        context.fillRect(centerX - labelWidth / 2, centerY - labelHeight / 2, labelWidth, labelHeight);
        context.fillStyle = '#f4f7f5';
        context.font = 'bold ' + fontSize + 'px sans-serif';
        context.textAlign = 'center';
        context.textBaseline = 'middle';
        context.fillText(label, centerX, centerY);
        context.restore();
    }

    function drawInteractiveObject() {
        var width = INTERACTIVE_OBJECT.right - INTERACTIVE_OBJECT.left;
        var height = INTERACTIVE_OBJECT.bottom - INTERACTIVE_OBJECT.top;

        context.fillStyle = '#151a1e';
        context.fillRect(
            INTERACTIVE_OBJECT.left - 4,
            INTERACTIVE_OBJECT.top - 4,
            width + 8,
            height + 8
        );
        context.fillStyle = '#a147a8';
        context.fillRect(
            INTERACTIVE_OBJECT.left,
            INTERACTIVE_OBJECT.top,
            width,
            height
        );
        context.strokeStyle = '#d9a0df';
        context.lineWidth = 3;
        context.strokeRect(
            INTERACTIVE_OBJECT.left + 5,
            INTERACTIVE_OBJECT.top + 5,
            width - 10,
            height - 10
        );
        drawObjectLabel(INTERACTIVE_OBJECT, 'interactable', 12);
    }

    function drawPlayer() {
        context.fillStyle = 'rgba(15, 18, 20, 0.6)';
        context.beginPath();
        context.ellipse(player.x, player.y + 9, PLAYER_RADIUS + 3, PLAYER_RADIUS / 2, 0, 0, Math.PI * 2);
        context.fill();

        context.fillStyle = '#48b2be';
        context.beginPath();
        context.ellipse(player.x, player.y, PLAYER_RADIUS, PLAYER_RADIUS + 2, 0, 0, Math.PI * 2);
        context.fill();
        context.strokeStyle = '#14373e';
        context.lineWidth = 2;
        context.stroke();

        context.fillStyle = '#b5eeec';
        context.beginPath();
        context.ellipse(player.x, player.y - 5, 8, 6, 0, 0, Math.PI * 2);
        context.fill();
    }

    function render() {
        drawFloor();
        drawWalls();
        drawConnectionDoor();
        drawInteractiveObject();
        drawPlayer();
    }

    function collidesWithInteractiveObject(x, y) {
        var nearestX = Math.max(INTERACTIVE_OBJECT.left, Math.min(x, INTERACTIVE_OBJECT.right));
        var nearestY = Math.max(INTERACTIVE_OBJECT.top, Math.min(y, INTERACTIVE_OBJECT.bottom));
        var dx = x - nearestX;
        var dy = y - nearestY;

        return dx * dx + dy * dy < PLAYER_RADIUS * PLAYER_RADIUS;
    }

    function canMoveTo(x, y) {
        var withinRoom = x >= ROOM.left + PLAYER_RADIUS
            && x <= ROOM.right - PLAYER_RADIUS
            && y >= ROOM.top + PLAYER_RADIUS
            && y <= ROOM.bottom - PLAYER_RADIUS;
        var withinCorridor = x >= ROOM.right - PLAYER_RADIUS
            && x <= CORRIDOR.right - PLAYER_RADIUS
            && y >= CORRIDOR.top + PLAYER_RADIUS
            && y <= CORRIDOR.bottom - PLAYER_RADIUS;

        return (withinRoom || withinCorridor) && !collidesWithInteractiveObject(x, y);
    }

    function handleMovement(event) {
        if (isNavigating) {
            return;
        }

        var key = event.key.toLowerCase();
        var dx = 0;
        var dy = 0;

        if (key === 'arrowup' || key === 'w') {
            dy = -MOVE_STEP;
        } else if (key === 'arrowdown' || key === 's') {
            dy = MOVE_STEP;
        } else if (key === 'arrowleft' || key === 'a') {
            dx = -MOVE_STEP;
        } else if (key === 'arrowright' || key === 'd') {
            dx = MOVE_STEP;
        } else {
            return;
        }

        event.preventDefault();
        if (dx > 0
            && player.x + dx > CORRIDOR.right - PLAYER_RADIUS
            && player.y >= CORRIDOR.top + PLAYER_RADIUS
            && player.y <= CORRIDOR.bottom - PLAYER_RADIUS) {
            isNavigating = true;
            window.location.assign('/final-room?from=left-room');
            return;
        }

        if (canMoveTo(player.x + dx, player.y)) {
            player.x += dx;
        }
        if (canMoveTo(player.x, player.y + dy)) {
            player.y += dy;
        }
        render();
    }

    window.addEventListener('keydown', handleMovement);
    refreshInventoryStatus();
    render();
})();
