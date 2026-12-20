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

    function drawRoom() {
        context.fillStyle = '#0c1017';
        context.fillRect(0, 0, 960, 640);

        context.fillStyle = '#161d26';
        context.beginPath();
        context.roundRect(35, 58, 890, 540, 18);
        context.fill();

        context.strokeStyle = '#5d6f7d';
        context.lineWidth = 5;
        context.stroke();

        context.fillStyle = '#30393e';
        context.fillRect(75, 95, 810, 475);
        drawGrid();
        if (room1) {
            room1.drawFloorLayer(context);
        }

        context.strokeStyle = '#69777c';
        context.lineWidth = 3;
        context.strokeRect(75, 95, 810, 475);

        context.fillStyle = '#dce1dc';
        context.font = 'bold 17px sans-serif';
        context.fillText('Ξ•Ξ“ΞΞ‘Ξ¤Ξ‘Ξ›Ξ•Ξ›Ξ•Ξ™ΞΞΞ•ΞΞ Ξ•Ξ΅Ξ“Ξ‘Ξ£Ξ¤Ξ—Ξ΅Ξ™Ξ', 95, 125);

        drawLegacyObject('lab-bench', drawDesk);
        drawLegacyObject('notebook', drawNotebook);
        drawLegacyObject('chest', drawChest);
        drawLegacyObject('door-top', drawFinalRoomDoor);

        if (room1) {
            room1.drawFurnitureLayer(context);
            room1.drawDoorLayer(context);
            room1.drawMarkerLayer(context);
        }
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
        context.fillText('Ξ Ξ‘Ξ“ΞΞΞ£', 245, 174);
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
        context.fillText('Ξ£Ξ·ΞΌΞµΞΉΟ‰ΞΌΞ±Ο„Ξ¬ΟΞΉΞΏ', 260, 265);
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
        context.fillText('Ξ£ΞµΞ½Ο„ΞΏΟΞΊΞΉ', 718, 329);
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

        context.fillStyle = '#ebe6d6';
        context.font = 'bold 12px sans-serif';
        context.fillText('Ξ¤Ξ•Ξ›Ξ™ΞΞ Ξ”Ξ©ΞΞ‘Ξ¤Ξ™Ξ', 420, 78);
    }

    function drawPlayerAvatar(x, y, label, fillColor, strokeColor) {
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
        var items = room1 && typeof room1.getDepthItems === 'function'
            ? room1.getDepthItems()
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
                                '#f6c2a8'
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
                        'Εσύ',
                        '#2a9d8f',
                        '#a8e6cf'
                    );
                }
            });
        }

        return items;
    }

    function render() {
        if (room1 && window.EscapeHubRoomRenderer) {
            window.EscapeHubRoomRenderer.renderFrame(context, {
                drawBackground: drawRoom,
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
        drawRoom();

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
                        '#f6c2a8'
                    );
                }
            });
        }

        if (positionInitialized) {
            drawPlayerAvatar(
                localPlayer.x,
                localPlayer.y,
                'Εσύ',
                '#2a9d8f',
                '#a8e6cf'
            );
        }

        if (room1) {
            room1.drawOverlayLayer(context);
        }
    }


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
                if (position) {
                    if (!Number.isFinite(position.x)
                        || !Number.isFinite(position.y)) {
                        throw new Error('Invalid saved player position.');
                    }

                    localPlayer.x = position.x;
                    localPlayer.y = position.y;
                }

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
        summary.textContent = 'Ξ›Ο…ΞΌΞ­Ξ½ΞΏΞΉ Ξ³ΟΞ―Ο†ΞΏΞΉ: ' + progress.solvedCount + '/'
            + progress.totalPuzzles + ' (' + progress.completionPercentage + '%)';
        bar.value = progress.completionPercentage;
        list.textContent = '';
        progress.puzzles.forEach(function (puzzle) {
            var item = document.createElement('li');
            var title = document.createElement('strong');
            title.textContent = puzzle.title + ' β€” ' + (puzzle.solved ? 'Ξ›Ο…ΞΌΞ­Ξ½ΞΏΟ‚' : 'Ξ•ΞΊΞΊΟΞµΞΌΞµΞ―');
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
                        setPuzzleProgressMessage('Ξ£Ο…Ξ½Ξ΄Ξ­ΟƒΞΏΟ… Ξ³ΞΉΞ± Ξ½Ξ± Ξ΄ΞµΞΉΟ‚ Ο„Ξ·Ξ½ ΞΊΞΏΞΉΞ½Ξ® Ο€ΟΟΞΏΞ΄ΞΏ.');
                    } else if (response.status === 403) {
                        setPuzzleProgressMessage('Ξ”ΞµΞ½ Ξ­Ο‡ΞµΞΉΟ‚ Ο€ΟΟΟƒΞ²Ξ±ΟƒΞ· ΟƒΟ„Ξ·Ξ½ Ο€ΟΟΞΏΞ΄ΞΏ Ξ±Ο…Ο„Ξ®Ο‚ Ο„Ξ·Ο‚ ΟƒΟ…Ξ½ΞµΞ΄ΟΞ―Ξ±Ο‚.');
                    } else if (response.status === 404) {
                        setPuzzleProgressMessage('Ξ— ΟƒΟ…Ξ½ΞµΞ΄ΟΞ―Ξ± Ξ΄ΞµΞ½ Ξ²ΟΞ­ΞΈΞ·ΞΊΞµ.');
                    } else if (response.status === 409) {
                        setPuzzleProgressMessage('Ξ— ΟƒΟ…Ξ½ΞµΞ΄ΟΞ―Ξ± Ξ΄ΞµΞ½ ΞµΞ―Ξ½Ξ±ΞΉ Ο€Ξ»Ξ­ΞΏΞ½ ΞµΞ½ΞµΟΞ³Ξ®.');
                    } else {
                        setPuzzleProgressMessage('Ξ”ΞµΞ½ Ξ®Ο„Ξ±Ξ½ Ξ΄Ο…Ξ½Ξ±Ο„Ξ® Ξ· Ο†ΟΟΟ„Ο‰ΟƒΞ· Ο„Ξ·Ο‚ ΞΊΞΏΞΉΞ½Ξ®Ο‚ Ο€ΟΞΏΟΞ΄ΞΏΟ….');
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
                setPuzzleProgressMessage('Ξ ΟΞΏΟƒΟ‰ΟΞΉΞ½Ο ΟƒΟ†Ξ¬Ξ»ΞΌΞ± ΟƒΟΞ½Ξ΄ΞµΟƒΞ·Ο‚. ΞΞ± Ξ³Ξ―Ξ½ΞµΞΉ Ξ½Ξ­Ξ± Ο€ΟΞΏΟƒΟ€Ξ¬ΞΈΞµΞΉΞ±.');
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
        positionInitialized = true;
        render();
    }

    window.addEventListener('keydown', function (event) {
        if (!positionInitialized) {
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

        if (moved) {
            render();
            pushLocalPosition();
        }
    });

    render();


})();
