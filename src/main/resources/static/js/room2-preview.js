/*
 * Room 2 interactive view / preview.
 * Supports WASD / Arrow movement, obstacle collision, and pressing E near
 * hint spots (records clues to the shared journal via EscapeHubRoom2Interactions)
 * or puzzle slots (submits answers via EscapeHubRoom2Interactions).
 */
(function () {
    'use strict';

    var canvas = document.getElementById('room2-canvas');
    var room = window.EscapeHubRoom2;
    var layout = window.EscapeHubRoom2Layout;
    var interactions = window.EscapeHubRoom2Interactions || null;

    if (!canvas || !room || !layout) {
        return;
    }

    var context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    var promptBanner = document.getElementById('room2-interaction-prompt');
    var dialog = document.getElementById('room2-interaction-dialog');
    var closeBtn = document.getElementById('room2-close-dialog');
    var dialogEyebrow = document.getElementById('room2-dialog-eyebrow');
    var dialogTitle = document.getElementById('room2-dialog-title');
    var dialogBody = document.getElementById('room2-dialog-body');
    var dialogFeedback = document.getElementById('room2-dialog-feedback');
    var puzzleForm = document.getElementById('room2-puzzle-form');
    var puzzleInput = document.getElementById('room2-puzzle-answer');

    var playerRadius = layout.playerRadius || 18;
    var moveStep = 12;
    var interactionDistance = 75;
    var player = room.getSpawn();
    var activePuzzleSlotId = null;

    var furnitureById = {};
    layout.furniture.forEach(function (item) {
        furnitureById[item.id] = item;
    });

    function resolveJoinCode() {
        var params = new URLSearchParams(window.location.search);
        var fromUrl = params.get('session') || params.get('joinCode');
        if (fromUrl) {
            return fromUrl.trim().toUpperCase();
        }
        try {
            return window.sessionStorage.getItem('escapehub.activeJoinCode');
        } catch (e) {
            return null;
        }
    }

    function resolveSessionId() {
        var params = new URLSearchParams(window.location.search);
        var fromUrl = params.get('sessionId');
        if (fromUrl) {
            return fromUrl.trim();
        }
        try {
            return window.sessionStorage.getItem('escapehub.activeSessionId');
        } catch (e) {
            return null;
        }
    }

    function distanceToRect(px, py, rect) {
        var closestX = Math.max(rect.x, Math.min(px, rect.x + rect.w));
        var closestY = Math.max(rect.y, Math.min(py, rect.y + rect.h));
        var dx = px - closestX;
        var dy = py - closestY;
        return Math.sqrt(dx * dx + dy * dy);
    }

    function findNearbyTarget() {
        if (!interactions) {
            return null;
        }
        var best = null;

        layout.hintSpots.forEach(function (spot) {
            var clue = interactions.getClueForHint(spot.id);
            if (!clue) {
                return;
            }
            var rect = furnitureById[spot.furnitureId]
                || { x: spot.anchor.x - 10, y: spot.anchor.y - 10, w: 20, h: 20 };
            var dist = distanceToRect(player.x, player.y, rect);
            if (dist <= interactionDistance && (!best || dist < best.dist)) {
                best = { kind: 'hint', id: spot.id, data: clue, dist: dist };
            }
        });

        layout.puzzleSlots.forEach(function (slot) {
            var puzzle = interactions.getPuzzleForSlot(slot.id);
            if (!puzzle) {
                return;
            }
            var rect = furnitureById[slot.furnitureId]
                || { x: slot.anchor.x - 10, y: slot.anchor.y - 10, w: 20, h: 20 };
            var dist = distanceToRect(player.x, player.y, rect);
            if (dist <= interactionDistance && (!best || dist < best.dist)) {
                best = { kind: 'puzzle', id: slot.id, data: puzzle, dist: dist };
            }
        });

        return best;
    }

    function updatePrompt() {
        if (!promptBanner) {
            return;
        }
        if (dialog && dialog.open) {
            promptBanner.hidden = true;
            return;
        }
        var target = findNearbyTarget();
        if (!target) {
            promptBanner.hidden = true;
            return;
        }
        promptBanner.textContent = target.kind === 'hint'
            ? 'E — Εξέταση στοιχείου: ' + target.data.title
            : 'E — Άνοιγμα γρίφου: ' + target.data.title;
        promptBanner.hidden = false;
    }

    function openDialog() {
        if (!dialog) {
            return;
        }
        if (typeof dialog.showModal === 'function') {
            dialog.showModal();
        } else {
            dialog.setAttribute('open', 'open');
        }
        updatePrompt();
    }

    function closeDialog() {
        if (!dialog) {
            return;
        }
        activePuzzleSlotId = null;
        if (typeof dialog.close === 'function') {
            dialog.close();
        } else {
            dialog.removeAttribute('open');
        }
        updatePrompt();
    }

    function handleHintInteraction(target) {
        activePuzzleSlotId = null;
        if (puzzleForm) {
            puzzleForm.hidden = true;
        }
        if (dialogEyebrow) {
            dialogEyebrow.textContent = 'Στοιχείο Δωματίου 2 · Κοινό Ημερολόγιο';
        }
        if (dialogTitle) {
            dialogTitle.textContent = target.data.title;
        }
        if (dialogBody) {
            dialogBody.textContent = target.data.summary;
        }

        var joinCode = resolveJoinCode();
        if (!joinCode) {
            if (dialogFeedback) {
                dialogFeedback.textContent =
                    'Προεπισκόπηση εκτός συνεδρίας — προσθέστε ?session=CODE για αυτόματη '
                    + 'καταχώρηση στο κοινό ημερολόγιο.';
            }
            openDialog();
            return;
        }

        if (dialogFeedback) {
            dialogFeedback.textContent = 'Καταχώρηση στο κοινό ημερολόγιο...';
        }
        openDialog();

        interactions.recordClueToJournal(joinCode, target.id)
            .then(function (result) {
                if (dialogFeedback) {
                    dialogFeedback.textContent = result.duplicate
                        ? 'Το στοιχείο υπάρχει ήδη στο κοινό ημερολόγιο της ομάδας.'
                        : 'Το στοιχείο καταχωρήθηκε στο κοινό ημερολόγιο της ομάδας!';
                }
            })
            .catch(function (error) {
                if (dialogFeedback) {
                    dialogFeedback.textContent = error.message;
                }
            });
    }

    function handlePuzzleInteraction(target) {
        activePuzzleSlotId = target.id;
        if (dialogEyebrow) {
            dialogEyebrow.textContent = 'Γρίφος Δωματίου 2';
        }
        if (dialogTitle) {
            dialogTitle.textContent = target.data.title;
        }
        if (dialogBody) {
            dialogBody.textContent = target.data.prompt || '';
        }
        if (dialogFeedback) {
            dialogFeedback.textContent = '';
        }
        if (puzzleInput) {
            puzzleInput.value = '';
        }
        if (puzzleForm) {
            puzzleForm.hidden = false;
        }
        openDialog();
        if (puzzleInput) {
            puzzleInput.focus();
        }
    }

    if (closeBtn) {
        closeBtn.addEventListener('click', closeDialog);
    }
    if (dialog) {
        dialog.addEventListener('click', function (event) {
            if (event.target === dialog) {
                closeDialog();
            }
        });
    }
    if (puzzleForm) {
        puzzleForm.addEventListener('submit', function (event) {
            event.preventDefault();
            if (!interactions || !activePuzzleSlotId) {
                return;
            }
            var sessionId = resolveSessionId();
            if (!sessionId) {
                if (dialogFeedback) {
                    dialogFeedback.textContent =
                        'Απαιτείται ενεργή συνεδρία (?sessionId=UUID) για έλεγχο απάντησης στον server.';
                }
                return;
            }
            if (dialogFeedback) {
                dialogFeedback.textContent = 'Έλεγχος απάντησης...';
            }
            interactions.submitRoom2Puzzle(sessionId, activePuzzleSlotId, puzzleInput ? puzzleInput.value : '')
                .then(function (result) {
                    if (dialogFeedback) {
                        dialogFeedback.textContent = result.message || 'Η απάντηση υποβλήθηκε.';
                    }
                })
                .catch(function (error) {
                    if (dialogFeedback) {
                        dialogFeedback.textContent = error.message;
                    }
                });
        });
    }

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
        updatePrompt();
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

        if (dialog && dialog.open) {
            if (event.key === 'Escape') {
                closeDialog();
            }
            return;
        }

        if (event.code === 'KeyE' || event.key.toLowerCase() === 'e') {
            var target = findNearbyTarget();
            if (target) {
                event.preventDefault();
                if (target.kind === 'hint') {
                    handleHintInteraction(target);
                } else {
                    handlePuzzleInteraction(target);
                }
            }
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