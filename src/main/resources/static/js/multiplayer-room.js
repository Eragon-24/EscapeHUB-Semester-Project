(function () {
    'use strict';

    var canvas = document.getElementById('room-canvas');
    if (!canvas) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    var storageKey = 'escapehub.activeSessionId';
    var sessionLeft = document.body.getAttribute('data-session-left') === 'true';
    var playerRadius = 18;
    var moveStep = 12;
    var localPlayer = { x: 480, y: 490 };
    var positionInitialized = false;

    window.escapeHubGetPlayerPosition = function () {
        return {
            x: localPlayer.x,
            y: localPlayer.y
        };
    };

    var otherPlayers = [];
    var pollIntervalMs = 30;
    var room1 = window.EscapeHubRoom1 || null;
    var obstacles = room1 ? room1.getObstacles() : [
        { minX: 150, minY: 180, maxX: 420, maxY: 290 },
        { minX: 680, minY: 195, maxX: 820, maxY: 305 },
        { minX: 430, minY: 92, maxX: 530, maxY: 142 }
    ];

    // Room connections: arrival through a door, and leaving through the doors of Room 1.
    var connections = window.EscapeHubRoomConnections || null;
    var avatar = window.EscapeHubPlayerAvatar || null;
    var roomDoors = room1 && typeof room1.getExitPoints === 'function' ? room1.getExitPoints() : [];
    var sessionCode = connections ? connections.sessionParam(window.location.search) : null;
    var arrivalPoint = connections
        ? connections.arrival('room-1', roomDoors, localPlayer, canMoveTo, window.location.search, playerRadius)
        : { x: localPlayer.x, y: localPlayer.y, from: null, door: null };
    var doorTracker = null;
    var leaving = false;
    var localFacing = arrivalPoint.from ? 'down' : 'up';
    // The final room door is always passable; the side doors follow the shared keys (syncRoomDoorLocks).
    var openDoors = { 'door-top': true };

    function resolveSessionId() {
        if (sessionLeft) {
            try {
                window.sessionStorage.removeItem(storageKey);
            } catch (e) {
                // Ignore storage restrictions
            }
            return null;
        }
        var fromAttr = canvas.getAttribute('data-session-id');
        var fromUrl = new URLSearchParams(window.location.search).get('sessionId');
        var resolved = fromAttr || fromUrl;

        if (resolved) {
            try {
                window.sessionStorage.setItem(storageKey, resolved);
            } catch (e) {
                // Ignore storage restrictions
            }
            if (!fromUrl && window.history && window.history.replaceState) {
                var url = new URL(window.location.href);
                url.searchParams.set('sessionId', resolved);
                window.history.replaceState(null, '', url.toString());
            }
            return resolved;
        }

        return null;
    }

    var sessionId = resolveSessionId();

    function clearStoredSession() {
        sessionId = null;
        otherPlayers = [];
        try {
            window.sessionStorage.removeItem(storageKey);
        } catch (e) {
            // Ignore storage restrictions
        }
        render();
    }

    function getCsrfHeaders() {
        var headers = { 'Content-Type': 'application/json' };
        var csrfInput = document.querySelector('input[name="_csrf"]');
        if (csrfInput && csrfInput.value) {
            headers['X-CSRF-TOKEN'] = csrfInput.value;
        }
        return headers;
    }

    function drawGrid() {
        context.strokeStyle = '#3a4448';
        context.lineWidth = 1;

        for (var x = 95; x < 885; x += 48) {
            context.beginPath();
            context.moveTo(x, 145);
            context.lineTo(x, 570);
            context.stroke();
        }

        for (var y = 160; y < 570; y += 48) {
            context.beginPath();
            context.moveTo(75, y);
            context.lineTo(885, y);
            context.stroke();
        }
    }


    function drawBackground() {
        if (window.EscapeHubRoom1Art) {
            window.EscapeHubRoom1Art.drawBackground(context);
            return;
        }

        // Compatibility fallback.
        context.fillStyle = '#0c1017';
        context.fillRect(0, 0, 960, 640);

        context.fillStyle = '#161d26';
        context.beginPath();
        context.roundRect(35, 58, 890, 540, 18);
        context.fill();

        context.strokeStyle = '#5d6f7d';
        context.lineWidth = 5;
        context.stroke();
    }

    function drawFloor() {
        if (window.EscapeHubRoom1Art) {
            window.EscapeHubRoom1Art.drawFloor(context);
        } else {
            // Compatibility fallback.
            context.fillStyle = '#30393e';
            context.fillRect(75, 95, 810, 475);

            drawGrid();

            context.strokeStyle = '#69777c';
            context.lineWidth = 3;
            context.strokeRect(75, 95, 810, 475);
        }

        // Keep existing room decorations.
        if (room1) {
            room1.drawFloorLayer(context);
        }
    }


    function drawBackObjects() {
        drawLegacyObject('door-top', drawFinalRoomDoor);
        if (room1) room1.drawDoorLayer(context);
    }

    function drawLegacyObject(id, defaultPainter) {
        if (!room1 || !room1.drawLegacyObject(context, id, defaultPainter)) {
            defaultPainter();
        }
    }

    function drawDesk() {
        context.fillStyle = '#695038';
        context.fillRect(150, 180, 270, 110);
        context.strokeStyle = '#9b774f';
        context.lineWidth = 4;
        context.strokeRect(150, 180, 270, 110);

        context.fillStyle = '#eedebe';
        context.font = 'bold 14px sans-serif';
        context.fillText('ΠΑΓΚΟΣ', 245, 174);
    }

    function drawNotebook() {
        context.fillStyle = '#cfc6a4';
        context.fillRect(272, 207, 42, 32);
        context.strokeStyle = '#5f523c';
        context.lineWidth = 2;
        context.beginPath();
        context.moveTo(293, 209);
        context.lineTo(293, 237);
        context.stroke();

        context.fillStyle = '#ebe6d6';
        context.font = '12px sans-serif';
        context.fillText('Σημειωματάριο', 260, 265);
    }

    function drawChest() {
        context.fillStyle = '#704227';
        context.fillRect(680, 195, 140, 110);
        context.strokeStyle = '#ae7a44';
        context.lineWidth = 4;
        context.strokeRect(680, 195, 140, 110);

        context.strokeStyle = '#e2ba5d';
        context.lineWidth = 3;
        context.beginPath();
        context.moveTo(750, 198);
        context.lineTo(750, 302);
        context.stroke();

        context.fillStyle = '#e2ba5d';
        context.fillRect(738, 238, 24, 30);
        context.fillStyle = '#ebe6d6';
        context.font = '12px sans-serif';
        context.fillText('Σεντούκι', 718, 329);
    }

    function drawFinalRoomDoor() {
        context.fillStyle = '#584136';
        context.fillRect(430, 92, 100, 50);
        context.strokeStyle = '#b1956a';
        context.lineWidth = 3;
        context.strokeRect(430, 92, 100, 50);

        context.fillStyle = '#e0be62';
        context.beginPath();
        context.arc(514, 118, 4, 0, Math.PI * 2);
        context.fill();
    }

    function drawPlayerAvatar(x, y, label, fillColor, strokeColor, model) {
        if (avatar && model) {
            avatar.draw(context, x, y, model);
            return;
        }
        context.fillStyle = 'rgba(15, 18, 20, 0.55)';
        context.beginPath();
        context.ellipse(x, y + 14, 18, 7, 0, 0, Math.PI * 2);
        context.fill();

        context.fillStyle = fillColor;
        context.beginPath();
        context.arc(x, y, playerRadius, 0, Math.PI * 2);
        context.fill();

        context.strokeStyle = strokeColor;
        context.lineWidth = 3;
        context.stroke();

        context.fillStyle = '#f4f7f5';
        context.font = 'bold 12px sans-serif';
        context.textAlign = 'center';
        context.fillText(label, x, y - 24);
        context.textAlign = 'start';
    }


    function collectDepthItems() {
        var legacyPainters = {
            'lab-bench': function () { drawLegacyObject('lab-bench', drawDesk); },
            'notebook': function () { drawLegacyObject('notebook', drawNotebook); },
            'chest': function () { drawLegacyObject('chest', drawChest); }
        };
        var items = room1 && typeof room1.getDepthItems === 'function'
            ? room1.getDepthItems(legacyPainters)
            : [];


        if (sessionId) {
            otherPlayers.forEach(function (player, index) {
                if (player && player.position
                    && Number.isFinite(player.position.x)
                    && Number.isFinite(player.position.y)) {
                    var position = player.position;
                    var label = player.username || ('Player ' + (index + 1));

                    items.push({
                        id: 'remote-player-' + index,
                        depth: position.y + playerRadius,
                        draw: function () {
                            drawPlayerAvatar(
                                position.x,
                                position.y,
                                label,
                                '#d97757',
                                '#f6c2a8',
                                { name: label, local: false }
                            );
                        }
                    });
                }
            });
        }

        if (positionInitialized) {
            var localX = localPlayer.x;
            var localY = localPlayer.y;

            items.push({
                id: 'local-player',
                depth: localY + playerRadius,
                draw: function () {
                    drawPlayerAvatar(
                        localX,
                        localY,
                        '\u0395\u03c3\u03cd',
                        '#2a9d8f',
                        '#a8e6cf',
                        { local: true, facing: localFacing }
                    );
                }
            });
        }

        return items;
    }

    function render() {
        if (room1 && window.EscapeHubRoomRenderer) {
            window.EscapeHubRoomRenderer.renderFrame(context, {
                drawBackground: drawBackground,
                drawFloor: drawFloor,
                drawBack: drawBackObjects,
                getDepthItems: collectDepthItems,
                drawForeground: function (ctx) {
                    room1.drawForegroundLayer(ctx);
                },
                drawOverlay: function (ctx) {
                    room1.drawMarkerLayer(ctx);
                    room1.drawOverlayLayer(ctx);
                }
            });
            return;
        }

        // Compatibility fallback if the shared renderer or Room 1 skeleton is unavailable.
        drawBackground();
        drawFloor();
        drawBackObjects();
        drawLegacyObject('lab-bench', drawDesk);
        drawLegacyObject('notebook', drawNotebook);
        drawLegacyObject('chest', drawChest);
        if (room1) {
            room1.drawFurnitureLayer(context);
            room1.drawMarkerLayer(context);
        }

        if (sessionId) {
            otherPlayers.forEach(function (player) {
                if (player && player.position) {
                    drawPlayerAvatar(
                        player.position.x,
                        player.position.y,
                        player.username,
                        '#d97757',
                        '#f6c2a8',
                        { name: player.username, local: false }
                    );
                }
            });
        }

        if (positionInitialized) {
            drawPlayerAvatar(
                localPlayer.x,
                localPlayer.y,
                '\u0395\u03c3\u03cd',
                '#2a9d8f',
                '#a8e6cf',
                { local: true, facing: localFacing }
            );
        }

        if (room1) {
            room1.drawOverlayLayer(context);
        }
    }

    function syncRoomDoorLocks() {
        if (!room1 || typeof room1.setDoorUnlocked !== 'function'
            || !window.EscapeHubSharedState) return;
        var keys = window.EscapeHubSharedState.current().collectedItems;
        openDoors['door-left'] = keys.indexOf('STORAGE_KEY') !== -1;
        openDoors['door-right'] = keys.indexOf('OFFICE_KEY') !== -1;
        room1.setDoorUnlocked('door-left', openDoors['door-left']);
        room1.setDoorUnlocked('door-right', openDoors['door-right']);
        render();
        var status = document.getElementById('room-door-status');
        if (status) {
            status.textContent = 'Πόρτα 2: ' + (keys.indexOf('STORAGE_KEY') !== -1 ? 'ανοιχτή' : 'κλειδωμένη')
                + ' · Πόρτα 3: ' + (keys.indexOf('OFFICE_KEY') !== -1 ? 'ανοιχτή' : 'κλειδωμένη');
        }
    }

    window.addEventListener('escapehub:progress', syncRoomDoorLocks);
    syncRoomDoorLocks();


    function canMoveTo(x, y) {
        if (x < 75 + playerRadius || x > 885 - playerRadius
            || y < 95 + playerRadius || y > 570 - playerRadius) {
            return false;
        }
        return obstacles.every(function (obstacle) {
            return !(x + playerRadius > obstacle.minX
                && x - playerRadius < obstacle.maxX
                && y + playerRadius > obstacle.minY
                && y - playerRadius < obstacle.maxY);
        });
    }

    function pushLocalPosition() {
        if (!sessionId) {
            return;
        }
        fetch('/api/v1/game-sessions/' + encodeURIComponent(sessionId) + '/player-position', {
            method: 'PUT',
            headers: getCsrfHeaders(),
            body: JSON.stringify({ x: localPlayer.x, y: localPlayer.y })
        })
            .then(function (response) {
                if (response.status === 403 || response.status === 404 || response.status === 409) {
                    clearStoredSession();
                }
            })
            .catch(function () {
                // Ignore transient network errors during live updates
            });
    }

    function initializeLocalPosition() {
        fetch('/api/v1/game-sessions/' + encodeURIComponent(sessionId)
            + '/player-position', {
            method: 'GET',
            headers: { 'Accept': 'application/json' }
        })
            .then(function (response) {
                if (response.status === 403
                    || response.status === 404
                    || response.status === 409) {
                    clearStoredSession();
                    throw new Error('The game session is no longer available.');
                }

                if (response.status === 204) {
                    return null;
                }

                if (!response.ok) {
                    throw new Error('Could not retrieve player position.');
                }

                return response.json();
            })
            .then(function (position) {
                if (arrivalPoint.from) {
                    // Arriving through a door wins over the last saved position.
                    localPlayer.x = arrivalPoint.x;
                    localPlayer.y = arrivalPoint.y;
                } else if (position) {
                    if (!Number.isFinite(position.x)
                        || !Number.isFinite(position.y)) {
                        throw new Error('Invalid saved player position.');
                    }

                    localPlayer.x = position.x;
                    localPlayer.y = position.y;
                }

                startDoorTracking();
                positionInitialized = true;
                render();

                pushLocalPosition();
                fetchOtherPlayers();
                window.setInterval(fetchOtherPlayers, pollIntervalMs);
            })
            .catch(function (error) {
                console.error('Player position initialization failed:', error);
            });
    }


    function fetchOtherPlayers() {
        if (!sessionId) {
            return;
        }
        fetch('/api/v1/game-sessions/' + encodeURIComponent(sessionId) + '/other-players', {
            method: 'GET',
            headers: { 'Accept': 'application/json' }
        })
            .then(function (response) {
                if (response.status === 403 || response.status === 404 || response.status === 409) {
                    clearStoredSession();
                    return null;
                }
                if (!response.ok) {
                    return null;
                }
                return response.json();
            })
            .then(function (players) {
                if (Array.isArray(players)) {
                    otherPlayers = players;
                    render();
                }
            })
            .catch(function () {
                // Ignore transient polling errors
            });
    }


    var puzzleProgressCard = document.getElementById('puzzle-progress-card');

    function setPuzzleProgressMessage(message) {
        var summary = document.getElementById('puzzle-progress-summary');
        if (summary) summary.textContent = message;
    }

    function clearPuzzleProgress() {
        var bar = document.getElementById('puzzle-progress-bar');
        var list = document.getElementById('puzzle-progress-list');
        if (bar) bar.value = 0;
        if (list) list.textContent = '';
    }

    function renderPuzzleProgress(progress) {
        var summary = document.getElementById('puzzle-progress-summary');
        var bar = document.getElementById('puzzle-progress-bar');
        var list = document.getElementById('puzzle-progress-list');
        if (!summary || !bar || !list || !progress) return;
        summary.textContent = 'Λυμένοι γρίφοι: ' + progress.solvedCount + '/'
            + progress.totalPuzzles + ' (' + progress.completionPercentage + '%)';
        bar.value = progress.completionPercentage;
        list.textContent = '';
        progress.puzzles.forEach(function (puzzle) {
            var item = document.createElement('li');
            var title = document.createElement('strong');
            title.textContent = puzzle.title + ' — ' + (puzzle.solved ? 'Λυμένος' : 'Εκκρεμεί');
            item.appendChild(title);
            if (puzzle.description) {
                var description = document.createElement('p');
                description.textContent = puzzle.description;
                item.appendChild(description);
            }
            list.appendChild(item);
        });
    }

    function fetchCommonPuzzleProgress() {
        if (!sessionId) return;
        fetch('/api/v1/game-sessions/' + encodeURIComponent(sessionId) + '/puzzle-progress', {
            method: 'GET',
            headers: { 'Accept': 'application/json' }
        })
            .then(function (response) {
                if (!response.ok) {
                    clearPuzzleProgress();
                    if (response.status === 401) {
                        setPuzzleProgressMessage('Συνδέσου για να δεις την κοινή πρόοδο.');
                    } else if (response.status === 403) {
                        setPuzzleProgressMessage('Δεν έχεις πρόσβαση στην πρόοδο αυτής της συνεδρίας.');
                    } else if (response.status === 404) {
                        setPuzzleProgressMessage('Η συνεδρία δεν βρέθηκε.');
                    } else if (response.status === 409) {
                        setPuzzleProgressMessage('Η συνεδρία δεν είναι πλέον ενεργή.');
                    } else {
                        setPuzzleProgressMessage('Δεν ήταν δυνατή η φόρτωση της κοινής προόδου.');
                    }
                    return null;
                }
                return response.json();
            })
            .then(function (progress) {
                if (progress) renderPuzzleProgress(progress);
            })
            .catch(function () {
                clearPuzzleProgress();
                setPuzzleProgressMessage('Προσωρινό σφάλμα σύνδεσης. Θα γίνει νέα προσπάθεια.');
            });
    }



    if (sessionId) {
        if (puzzleProgressCard) puzzleProgressCard.hidden = false;

        window.addEventListener('pagehide', function () {
            if (!sessionId) {
                return;
            }

            fetch('/api/v1/game-sessions/' + encodeURIComponent(sessionId)
                + '/player-position', {
                method: 'DELETE',
                headers: getCsrfHeaders(),
                credentials: 'same-origin',
                keepalive: true
            });
        });

        fetchCommonPuzzleProgress();
        window.setInterval(fetchCommonPuzzleProgress, 3000);

        initializeLocalPosition();
    } else {
        // Standalone demo room: allow local movement without a session.
        if (arrivalPoint.from) {
            localPlayer.x = arrivalPoint.x;
            localPlayer.y = arrivalPoint.y;
        }
        startDoorTracking();
        positionInitialized = true;
        render();
    }

    if (arrivalPoint.from && connections) {
        connections.announceArrival('room-1', sessionCode);
    }

    function startDoorTracking() {
        if (connections) {
            doorTracker = connections.createDoorTracker(roomDoors, localPlayer.x, localPlayer.y);
        }
    }

    function showDoorMessage(message) {
        var status = document.getElementById('room-door-status');
        if (status) {
            status.textContent = message;
        }
    }

    /** Leaves Room 1 when the player has just stepped onto the trigger zone of a passable door. */
    function checkDoors() {
        if (!doorTracker || leaving) {
            return;
        }
        var door = doorTracker.update(localPlayer.x, localPlayer.y);
        if (!door || !connections.destination('room-1', door.id)) {
            return;
        }
        if (openDoors[door.id] !== true) {
            showDoorMessage('Η πόρτα «' + door.label + '» είναι κλειδωμένη.');
            return;
        }
        leaving = connections.go('room-1', door.id, sessionCode);
    }

    window.addEventListener('keydown', function (event) {
        if (!positionInitialized || leaving) {
            return;
        }

        if (event.target && (event.target.tagName === 'INPUT'
            || event.target.tagName === 'TEXTAREA')) {
            return;
        }

        var dx = 0;
        var dy = 0;
        var key = event.key.toLowerCase();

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

        if (dx !== 0 && canMoveTo(localPlayer.x + dx, localPlayer.y)) {
            localPlayer.x += dx;
            moved = true;
        }

        if (dy !== 0 && canMoveTo(localPlayer.x, localPlayer.y + dy)) {
            localPlayer.y += dy;
            moved = true;
        }

        if (avatar) {
            localFacing = avatar.facingFor(dx, dy, localFacing);
        }

        if (moved) {
            render();
            pushLocalPosition();
            checkDoors();
        } else {
            render();
        }
    });
    window.addEventListener('room1ArtAssetsLoaded', render);
    render();


})();
