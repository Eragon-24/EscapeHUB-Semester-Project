/*
 * Room 2 movement preview.
 * Uses the same local player appearance and WASD / Arrow movement as Room 1 & Room 3.
 * Open /room2-preview.html or /room2-preview.html?room2Debug=1.
 *
 * Player movement remains local to this preview; other players are not synchronized here.
 * Journal and puzzle interactions still use the authenticated shared-session APIs.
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
    var connections = window.EscapeHubRoomConnections || null;
    var avatar = window.EscapeHubPlayerAvatar || null;
    var player = room.getSpawn();
    if (connections) {
        var arrived = connections.arrival('room-2', layout.doors, player, canMoveTo,
            window.location.search, playerRadius);
        player = { x: arrived.x, y: arrived.y };
    }
    var facing = 'down';
    var doorTracker = connections ? connections.createDoorTracker(layout.doors, player.x, player.y) : null;
    var leaving = false;
    var sessionForm = document.getElementById('room2-session-form');
    var sessionCodeInput = document.getElementById('room2-session-code');
    var sessionStatus = document.getElementById('room2-session-status');
    var interactionCard = document.getElementById('room2-interaction-card');
    var interactionTitle = document.getElementById('room2-interaction-title');
    var interactionPrompt = document.getElementById('room2-interaction-prompt');
    var interactionForm = document.getElementById('room2-interaction-form');
    var interactionFeedback = document.getElementById('room2-interaction-feedback');
    var journalLink = document.getElementById('room2-journal-link');
    var joinCode = null;
    var sessionId = null;
    var puzzlePrompts = {};
    var nearbyTarget = null;
    var interactionRadius = 120;

    function responseBody(response) {
        return response.json().catch(function () {
            return {};
        }).then(function (body) {
            if (!response.ok) {
                throw new Error(body.error || 'Could not load this session. Check the code and try again.');
            }
            return body;
        });
    }

    function connectToSession(code) {
        var cleanCode = (code || '').trim().toUpperCase();
        if (!/^[A-Z0-9]{6}$/.test(cleanCode)) {
            sessionStatus.textContent = 'Enter a valid six-character session code.';
            return;
        }

        sessionStatus.textContent = 'Connecting to the session...';
        window.EscapeHubRoom2Interactions.enterRoom2(cleanCode).then(function (state) {
            joinCode = cleanCode;
            sessionId = state.sessionId;
            sessionCodeInput.value = cleanCode;
            sessionStatus.textContent = 'Connected. Move near a blue i or yellow ? and press E.';
            return fetch('/game-sessions/' + encodeURIComponent(sessionId) + '/puzzles', {
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            }).then(responseBody);
        }).then(function (puzzles) {
            puzzlePrompts = {};
            puzzles.forEach(function (puzzle) {
                puzzlePrompts[puzzle.id] = puzzle;
            });
        }).catch(function (error) {
            sessionStatus.textContent = error.message;
        });
    }

    function findNearbyTarget() {
        var targets = [];
        layout.hintSpots.forEach(function (spot) {
            targets.push({kind: 'hint', value: spot});
        });
        layout.puzzleSlots.forEach(function (slot) {
            targets.push({kind: 'puzzle', value: slot});
        });

        var nearest = null;
        var nearestDistance = interactionRadius;
        targets.forEach(function (target) {
            var dx = player.x - target.value.anchor.x;
            var dy = player.y - target.value.anchor.y;
            var distance = Math.sqrt(dx * dx + dy * dy);
            if (distance <= nearestDistance) {
                nearest = target;
                nearestDistance = distance;
            }
        });
        return nearest;
    }

    function updateNearbyTarget() {
        nearbyTarget = findNearbyTarget();
        var status = document.getElementById('room2-nearby-status');
        if (!status) {
            return;
        }
        if (!nearbyTarget) {
            status.textContent = 'Move close to a blue i or yellow ? marker, then press E to interact.';
            return;
        }
        var mapping = nearbyTarget.kind === 'hint'
            ? window.EscapeHubRoom2Interactions.getClueForHint(nearbyTarget.value.id)
            : window.EscapeHubRoom2Interactions.getPuzzleForSlot(nearbyTarget.value.id);
        status.textContent = 'Nearby: ' + mapping.title + ' — press E to interact.';
    }

    function showClueResult(target) {
        var clue = window.EscapeHubRoom2Interactions.getClueForHint(target.id);
        interactionCard.hidden = false;
        interactionTitle.textContent = clue.title;
        interactionPrompt.textContent = clue.summary;
        interactionForm.replaceChildren();
        interactionFeedback.textContent = 'Adding this clue to the shared journal...';
        journalLink.hidden = true;

        window.EscapeHubRoom2Interactions.recordClueToJournal(joinCode, target.id)
            .then(function (result) {
                interactionFeedback.textContent = result.duplicate
                    ? 'This clue is already in the shared journal.'
                    : 'Clue added to the shared journal.';
                journalLink.href = '/game-sessions/' + encodeURIComponent(joinCode) + '/journal/view';
                journalLink.hidden = false;
            }).catch(function (error) {
                interactionFeedback.textContent = error.message;
            });
    }

    function showPuzzleForm(target) {
        var slot = window.EscapeHubRoom2Interactions.getPuzzleForSlot(target.id);
        var puzzle = puzzlePrompts[slot.puzzleId];
        interactionCard.hidden = false;
        interactionTitle.textContent = slot.title;
        interactionForm.replaceChildren();
        journalLink.hidden = true;

        if (!puzzle) {
            interactionPrompt.textContent = 'This puzzle is not available in the connected session yet.';
            interactionFeedback.textContent = 'Return to the Room 2 game and connect to its active session.';
            return;
        }

        interactionPrompt.textContent = puzzle.prompt;
        interactionFeedback.textContent = '';
        var form = document.createElement('form');
        var label = document.createElement('label');
        var answer = document.createElement('input');
        var submit = document.createElement('button');
        label.textContent = 'Answer';
        label.htmlFor = 'room2-puzzle-answer';
        answer.id = 'room2-puzzle-answer';
        answer.name = 'answer';
        answer.type = 'text';
        answer.required = true;
        submit.type = 'submit';
        submit.textContent = 'Submit answer';
        form.appendChild(label);
        form.appendChild(answer);
        form.appendChild(submit);
        form.addEventListener('submit', function (event) {
            event.preventDefault();
            submit.disabled = true;
            interactionFeedback.textContent = 'Checking your answer...';
            window.EscapeHubRoom2Interactions.submitRoom2Puzzle(sessionId, target.id, answer.value)
                .then(function (result) {
                    interactionFeedback.textContent = result.message;
                    if (result.status === 'ACCEPTED' || result.status === 'ALREADY_SOLVED') {
                        answer.disabled = true;
                        submit.disabled = true;
                    } else {
                        submit.disabled = false;
                    }
                }).catch(function (error) {
                    interactionFeedback.textContent = error.message;
                    submit.disabled = false;
                });
        });
        interactionForm.appendChild(form);
        answer.focus();
    }

    function interactWithNearbyTarget() {
        if (!nearbyTarget) {
            return;
        }
        if (!joinCode || !sessionId) {
            sessionStatus.textContent = 'Connect to an active session before interacting.';
            sessionCodeInput.focus();
            return;
        }
        if (nearbyTarget.kind === 'hint') {
            showClueResult(nearbyTarget.value);
        } else {
            showPuzzleForm(nearbyTarget.value);
        }
    }

    function drawPlayerAvatar(ctx, x, y) {
        if (avatar) {
            avatar.draw(ctx, x, y, { local: true, facing: facing });
            return;
        }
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
        updateNearbyTarget();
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
            || event.target.tagName === 'BUTTON'
            || event.target.tagName === 'SELECT'
        )) {
            return;
        }

        if (leaving) {
            return;
        }
        var key = event.key.toLowerCase();
        if (key === 'e') {
            event.preventDefault();
            interactWithNearbyTarget();
            return;
        }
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

        if (avatar) {
            facing = avatar.facingFor(dx, dy, facing);
        }
        render();
        if (moved && doorTracker) {
            var door = doorTracker.update(player.x, player.y);
            if (door && connections.destination('room-2', door.id)) {
                leaving = connections.go('room-2', door.id,
                    joinCode || connections.sessionParam(window.location.search));
            }
        }
    });

    sessionForm.addEventListener('submit', function (event) {
        event.preventDefault();
        connectToSession(sessionCodeInput.value);
    });

    var requestedSession = new URLSearchParams(window.location.search).get('session');
    if (requestedSession) {
        sessionCodeInput.value = requestedSession;
        connectToSession(requestedSession);
    }

    window.EscapeHubRoom2PreviewRender = render;
    render();
})();
