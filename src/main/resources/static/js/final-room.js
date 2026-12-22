(function () {
    'use strict';

    var canvas = document.getElementById('final-room-canvas');
    if (!canvas) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    var ROOM = {
        left: 100,
        top: 90,
        right: 900,
        bottom: 890
    };
    var EXIT_DOOR = {
        left: 425,
        right: 575
    };
    var CORRIDOR = {
        left: 430,
        right: 570,
        bottom: 1070
    };
    var SIDE_DOORS = {
        right: { top: 190, bottom: 310 },
        left: { top: 670, bottom: 790 }
    };
    var PILLARS = [
        { left: ROOM.left, top: ROOM.top + 330, right: ROOM.left + 100, bottom: ROOM.top + 470 },
        { left: ROOM.right - 100, top: ROOM.top + 330, right: ROOM.right, bottom: ROOM.top + 470 }
    ];
    var GENERIC_OBJECTS = [
        { left: 672, top: 108, right: 868, bottom: 160 },
        { left: 118, top: 299, right: 196, bottom: 367 },
        { left: 118, top: 570, right: 204, bottom: 638 },
        { left: 804, top: 570, right: 880, bottom: 638 },
        { left: 137, top: 810, right: 224, bottom: 874 },
        { left: 268, top: 808, right: 388, bottom: 872 },
        { left: 605, top: 820, right: 768, bottom: 867 }
    ];
    var MOVABLE_OBJECTS = [
        { left: 250, top: 100, right: 358, bottom: 176 },
        { left: 120, top: 174, right: 203, bottom: 262 }
    ];
    var MESSAGE_OBJECT = { left: 804, top: 653, right: 880, bottom: 858 };
    var SOLID_OBJECTS = PILLARS.concat(GENERIC_OBJECTS, MOVABLE_OBJECTS, [MESSAGE_OBJECT]);
    var CENTRAL_MECHANISM = {
        x: (ROOM.left + ROOM.right) / 2,
        y: (ROOM.top + ROOM.bottom) / 2,
        ringRadius: 140,
        coreRadius: 100
    };
    var MAIN_STAR = { x: 162, y: 135, radius: 32 };
    var MAIN_STAR_STORAGE_KEY = 'escapehub.main-room.yellow-star';
    var RIGHT_STAR_STORAGE_KEY = 'escapehub.right-room.yellow-star';
    var PLAYER_RADIUS = 19;
    var MOVE_STEP = 12;
    var isNavigating = false;
    var mechanismActive = false;
    var inventoryStatus = document.getElementById('inventory-status');
    var starStatus = document.getElementById('main-star-status');
    var mainStarCollected = false;
    var previousRoom = new URLSearchParams(window.location.search).get('from');
    var player = previousRoom === 'right-room'
        ? { x: ROOM.right - PLAYER_RADIUS - 12, y: SIDE_DOORS.right.top + 60 }
        : previousRoom === 'left-room'
            ? { x: ROOM.left + PLAYER_RADIUS + 12, y: SIDE_DOORS.left.top + 60 }
            : { x: 500, y: 1050 };

    function refreshInventoryStatus() {
        try {
            mainStarCollected = window.sessionStorage.getItem(MAIN_STAR_STORAGE_KEY) === 'true';
            var collectedItems = [];
            if (window.sessionStorage.getItem(RIGHT_STAR_STORAGE_KEY) === 'true') {
                collectedItems.push('Αστέρι δεξιού θαλάμου');
            }
            if (mainStarCollected) {
                collectedItems.push('Αστέρι κύριου δωματίου');
            }
            if (inventoryStatus) {
                inventoryStatus.textContent = collectedItems.length > 0
                    ? 'Απόθεμα: ' + collectedItems.join(' · ')
                    : 'Απόθεμα: Κενό';
            }
        } catch (error) {
            if (inventoryStatus) {
                inventoryStatus.textContent = 'Δεν ήταν δυνατή η πρόσβαση στο απόθεμα.';
            }
        }
    }

    function drawFloor() {
        context.fillStyle = '#0c1017';
        context.fillRect(0, 0, canvas.width, canvas.height);

        context.fillStyle = '#30393e';
        context.fillRect(ROOM.left, ROOM.top, ROOM.right - ROOM.left, ROOM.bottom - ROOM.top);
        context.fillRect(
            CORRIDOR.left,
            ROOM.bottom,
            CORRIDOR.right - CORRIDOR.left,
            CORRIDOR.bottom - ROOM.bottom
        );

        context.save();
        context.beginPath();
        context.rect(ROOM.left, ROOM.top, ROOM.right - ROOM.left, ROOM.bottom - ROOM.top);
        context.rect(
            CORRIDOR.left,
            ROOM.bottom,
            CORRIDOR.right - CORRIDOR.left,
            CORRIDOR.bottom - ROOM.bottom
        );
        context.clip();

        context.strokeStyle = '#3a4448';
        context.lineWidth = 1;
        for (var x = ROOM.left + 20; x < ROOM.right; x += 48) {
            context.beginPath();
            context.moveTo(x, ROOM.top);
            context.lineTo(x, CORRIDOR.bottom);
            context.stroke();
        }
        for (var y = ROOM.top + 18; y < CORRIDOR.bottom; y += 48) {
            context.beginPath();
            context.moveTo(ROOM.left, y);
            context.lineTo(ROOM.right, y);
            context.stroke();
        }
        context.restore();
    }

    function drawWalls() {
        context.strokeStyle = '#69777c';
        context.lineWidth = 6;
        context.lineJoin = 'miter';
        context.beginPath();
        context.moveTo(ROOM.left, ROOM.bottom);
        context.lineTo(ROOM.left, SIDE_DOORS.left.bottom);
        context.moveTo(ROOM.left, SIDE_DOORS.left.top);
        context.lineTo(ROOM.left, ROOM.top);
        context.lineTo(EXIT_DOOR.left, ROOM.top);
        context.moveTo(EXIT_DOOR.right, ROOM.top);
        context.lineTo(ROOM.right, ROOM.top);
        context.lineTo(ROOM.right, SIDE_DOORS.right.top);
        context.moveTo(ROOM.right, SIDE_DOORS.right.bottom);
        context.lineTo(ROOM.right, ROOM.bottom);
        context.moveTo(ROOM.left, ROOM.bottom);
        context.lineTo(CORRIDOR.left, ROOM.bottom);
        context.moveTo(CORRIDOR.right, ROOM.bottom);
        context.lineTo(ROOM.right, ROOM.bottom);
        context.moveTo(CORRIDOR.left, ROOM.bottom);
        context.lineTo(CORRIDOR.left, CORRIDOR.bottom);
        context.moveTo(CORRIDOR.right, ROOM.bottom);
        context.lineTo(CORRIDOR.right, CORRIDOR.bottom);
        context.lineTo(CORRIDOR.left, CORRIDOR.bottom);
        context.stroke();

        context.strokeStyle = '#477d88';
        context.lineWidth = 4;
        context.beginPath();
        context.moveTo(CORRIDOR.left + 12, CORRIDOR.bottom - 3);
        context.lineTo(CORRIDOR.right - 12, CORRIDOR.bottom - 3);
        context.stroke();

        context.fillStyle = '#bac5d0';
        context.font = 'bold 14px sans-serif';
        context.textAlign = 'center';
        context.fillText('ΕΙΣΟΔΟΣ', canvas.width / 2, CORRIDOR.bottom + 22);
    }

    function drawExitDoor() {
        var width = EXIT_DOOR.right - EXIT_DOOR.left;
        var x = EXIT_DOOR.left;
        var y = ROOM.top - 9;

        context.fillStyle = '#151a1e';
        context.fillRect(x, y, width, 18);
        context.strokeStyle = '#b1956a';
        context.lineWidth = 3;
        context.strokeRect(x, y, width, 18);

        context.fillStyle = '#584332';
        context.fillRect(x + 5, y + 4, width - 10, 10);
        context.strokeStyle = '#c2a16a';
        context.lineWidth = 2;
        context.strokeRect(x + 5, y + 4, width - 10, 10);

        context.fillStyle = '#e0be62';
        context.beginPath();
        context.arc(EXIT_DOOR.right - 18, ROOM.top + 5, 3, 0, Math.PI * 2);
        context.fill();

        context.fillStyle = '#bac5d0';
        context.font = 'bold 14px sans-serif';
        context.textAlign = 'center';
        context.fillText('ΕΞΟΔΟΣ', canvas.width / 2, ROOM.top - 17);
    }

    function drawSideDoor(x, door, insideDirection) {
        var height = door.bottom - door.top;
        var centerY = door.top + height / 2;

        context.fillStyle = '#151a1e';
        context.fillRect(x - 9, door.top, 18, height);
        context.strokeStyle = '#b1956a';
        context.lineWidth = 3;
        context.strokeRect(x - 9, door.top, 18, height);

        context.fillStyle = '#584332';
        context.fillRect(x - 5, door.top + 5, 10, height - 10);
        context.strokeStyle = '#c2a16a';
        context.lineWidth = 2;
        context.strokeRect(x - 5, door.top + 5, 10, height - 10);

        context.fillStyle = '#e0be62';
        context.beginPath();
        context.arc(x + insideDirection * 2, centerY, 3, 0, Math.PI * 2);
        context.fill();
    }

    function drawDoors() {
        drawExitDoor();
        drawSideDoor(ROOM.right, SIDE_DOORS.right, -1);
        drawSideDoor(ROOM.left, SIDE_DOORS.left, 1);
    }

    function drawPillars() {
        PILLARS.forEach(function (pillar) {
            var width = pillar.right - pillar.left;
            var height = pillar.bottom - pillar.top;

            context.fillStyle = '#151a1e';
            context.fillRect(pillar.left - 5, pillar.top - 5, width + 10, height + 10);
            context.fillStyle = '#46545a';
            context.fillRect(pillar.left, pillar.top, width, height);
            context.fillStyle = '#647278';
            context.fillRect(pillar.left + 8, pillar.top + 8, width - 16, height - 16);
            context.strokeStyle = '#a0aaa8';
            context.lineWidth = 2;
            context.strokeRect(pillar.left + 8, pillar.top + 8, width - 16, height - 16);

            context.strokeStyle = '#3a4448';
            context.lineWidth = 3;
            context.beginPath();
            context.moveTo(pillar.left + 12, pillar.top + 30);
            context.lineTo(pillar.right - 12, pillar.top + 30);
            context.moveTo(pillar.left + 12, pillar.bottom - 30);
            context.lineTo(pillar.right - 12, pillar.bottom - 30);
            context.stroke();
        });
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

    function drawRectangularObject(object, fillColor, borderColor, label) {
        var width = object.right - object.left;
        var height = object.bottom - object.top;

        context.fillStyle = '#151a1e';
        context.fillRect(object.left - 4, object.top - 4, width + 8, height + 8);
        context.fillStyle = fillColor;
        context.fillRect(object.left, object.top, width, height);
        context.strokeStyle = borderColor;
        context.lineWidth = 3;
        context.strokeRect(object.left + 4, object.top + 4, width - 8, height - 8);
        context.strokeStyle = 'rgba(20, 25, 29, 0.45)';
        context.lineWidth = 2;
        context.beginPath();
        context.moveTo(object.left + 10, object.top + 12);
        context.lineTo(object.right - 10, object.top + 12);
        context.stroke();
        drawObjectLabel(object, label, 10);
    }

    function drawRoomObjects() {
        GENERIC_OBJECTS.forEach(function (object) {
            drawRectangularObject(object, '#858585', '#b4b4b4', 'generic');
        });
        MOVABLE_OBJECTS.forEach(function (object) {
            drawRectangularObject(object, '#009fe3', '#83d9ff', 'movable');
        });
        drawRectangularObject(MESSAGE_OBJECT, '#f2a0bf', '#ffd4e1', 'hint');
    }

    function drawCentralMechanism() {
        context.fillStyle = '#4149d2';
        context.beginPath();
        context.arc(CENTRAL_MECHANISM.x, CENTRAL_MECHANISM.y, CENTRAL_MECHANISM.ringRadius, 0, Math.PI * 2);
        context.fill();
        context.strokeStyle = '#6972f0';
        context.lineWidth = 3;
        context.stroke();

        context.fillStyle = '#ed1f2c';
        context.beginPath();
        context.arc(CENTRAL_MECHANISM.x, CENTRAL_MECHANISM.y, CENTRAL_MECHANISM.coreRadius, 0, Math.PI * 2);
        context.fill();

        context.save();
        context.strokeStyle = mechanismActive ? '#ffd4d7' : '#9b2029';
        context.lineWidth = mechanismActive ? 7 : 4;
        if (mechanismActive) {
            context.shadowColor = '#ff3545';
            context.shadowBlur = 24;
        }
        context.beginPath();
        context.arc(CENTRAL_MECHANISM.x, CENTRAL_MECHANISM.y, CENTRAL_MECHANISM.coreRadius, 0, Math.PI * 2);
        context.stroke();
        context.restore();
    }

    function drawMainStar() {
        if (mainStarCollected) {
            return;
        }

        context.save();
        if (isVeryCloseToMainStar()) {
            context.shadowColor = '#ffe36a';
            context.shadowBlur = 24;
            context.fillStyle = 'rgba(242, 199, 68, 0.18)';
            context.beginPath();
            context.arc(MAIN_STAR.x, MAIN_STAR.y, MAIN_STAR.radius + 16, 0, Math.PI * 2);
            context.fill();
        }

        context.beginPath();
        for (var point = 0; point < 10; point += 1) {
            var radius = point % 2 === 0 ? MAIN_STAR.radius : MAIN_STAR.radius * 0.45;
            var angle = -Math.PI / 2 + point * Math.PI / 5;
            var x = MAIN_STAR.x + Math.cos(angle) * radius;
            var y = MAIN_STAR.y + Math.sin(angle) * radius;
            if (point === 0) {
                context.moveTo(x, y);
            } else {
                context.lineTo(x, y);
            }
        }
        context.closePath();
        context.fillStyle = '#f2c744';
        context.fill();
        context.strokeStyle = '#9b6b18';
        context.lineWidth = 3;
        context.stroke();
        drawObjectLabel({
            left: MAIN_STAR.x - MAIN_STAR.radius,
            right: MAIN_STAR.x + MAIN_STAR.radius,
            top: MAIN_STAR.y - MAIN_STAR.radius,
            bottom: MAIN_STAR.y + MAIN_STAR.radius
        }, 'pickable', 8);
        context.restore();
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
        drawDoors();
        drawPillars();
        drawRoomObjects();
        drawCentralMechanism();
        drawMainStar();
        drawPlayer();
    }

    function collidesWithObject(x, y, object) {
        var nearestX = Math.max(object.left, Math.min(x, object.right));
        var nearestY = Math.max(object.top, Math.min(y, object.bottom));
        var dx = x - nearestX;
        var dy = y - nearestY;

        return dx * dx + dy * dy < PLAYER_RADIUS * PLAYER_RADIUS;
    }

    function collidesWithMechanismCore(x, y) {
        var dx = x - CENTRAL_MECHANISM.x;
        var dy = y - CENTRAL_MECHANISM.y;
        var collisionRadius = CENTRAL_MECHANISM.coreRadius + PLAYER_RADIUS;

        return dx * dx + dy * dy < collisionRadius * collisionRadius;
    }

    function isNearMainStar() {
        var dx = player.x - MAIN_STAR.x;
        var dy = player.y - MAIN_STAR.y;
        var interactionRange = MAIN_STAR.radius + PLAYER_RADIUS + 12;

        return dx * dx + dy * dy <= interactionRange * interactionRange;
    }

    function isVeryCloseToMainStar() {
        var dx = player.x - MAIN_STAR.x;
        var dy = player.y - MAIN_STAR.y;
        var glowRange = MAIN_STAR.radius + PLAYER_RADIUS + 26;

        return dx * dx + dy * dy <= glowRange * glowRange;
    }

    function collectMainStar() {
        if (mainStarCollected || !isNearMainStar()) {
            return;
        }

        try {
            window.sessionStorage.setItem(MAIN_STAR_STORAGE_KEY, 'true');
        } catch (error) {
            if (starStatus) {
                starStatus.textContent = 'Δεν ήταν δυνατή η αποθήκευση του αστεριού στο απόθεμα.';
            }
            return;
        }

        mainStarCollected = true;
        refreshInventoryStatus();
        if (starStatus) {
            starStatus.textContent = 'Πήρες το κίτρινο αστέρι μαζί σου.';
        }
        render();
    }

    function canMoveTo(x, y) {
        var withinRoom = x >= ROOM.left + PLAYER_RADIUS
            && x <= ROOM.right - PLAYER_RADIUS
            && y >= ROOM.top + PLAYER_RADIUS
            && y <= ROOM.bottom - PLAYER_RADIUS;
        var withinCorridor = x >= CORRIDOR.left + PLAYER_RADIUS
            && x <= CORRIDOR.right - PLAYER_RADIUS
            && y >= ROOM.bottom - PLAYER_RADIUS
            && y <= CORRIDOR.bottom - PLAYER_RADIUS;

        if (!withinRoom && !withinCorridor) {
            return false;
        }

        return !collidesWithMechanismCore(x, y) && !SOLID_OBJECTS.some(function (object) {
            return collidesWithObject(x, y, object);
        });
    }

    function handleMovement(event) {
        if (isNavigating) {
            return;
        }

        var key = event.key.toLowerCase();
        if (key === 'e') {
            event.preventDefault();
            collectMainStar();
            return;
        }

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
        if (dx < 0
            && player.x + dx < ROOM.left + PLAYER_RADIUS
            && player.y >= SIDE_DOORS.left.top + PLAYER_RADIUS
            && player.y <= SIDE_DOORS.left.bottom - PLAYER_RADIUS) {
            isNavigating = true;
            window.location.assign('/left-room?from=final-room');
            return;
        }
        if (dx > 0
            && player.x + dx > ROOM.right - PLAYER_RADIUS
            && player.y >= SIDE_DOORS.right.top + PLAYER_RADIUS
            && player.y <= SIDE_DOORS.right.bottom - PLAYER_RADIUS) {
            isNavigating = true;
            window.location.assign('/right-room?from=final-room');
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

    window.addEventListener('escapehub:main-room-condition-completed', function () {
        if (mechanismActive) {
            return;
        }
        mechanismActive = true;
        render();
    });
    window.addEventListener('keydown', handleMovement);
    refreshInventoryStatus();
    render();
})();
