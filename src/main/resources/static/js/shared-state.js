/*
 * US-015: browser side of the real-time shared game state.
 *
 * Opens one Server-Sent Events connection for the player's game session and keeps a local COPY of the state.
 * The server stays authoritative: send() only asks the server to change the state, and the local copy changes
 * only when the server publishes an update. Later gameplay stories use window.EscapeHubSharedState.
 */
(function () {
    'use strict';

    var card = document.getElementById('shared-state-card');
    if (!card) {
        return;
    }

    var sessionId = card.getAttribute('data-session-id');
    var statusElement = document.getElementById('shared-state-status');
    var listElement = document.getElementById('shared-state-list');
    var exitStatusElement = document.getElementById('exit-status');
    var stageStatusElement = document.getElementById('stage-status');
    var STAGE_NAMES = {exit: 'Έξοδος', 'lab-power': 'Τροφοδοσία εργαστηρίου'};
    var csrfToken = metaContent('_csrf');
    var csrfHeader = metaContent('_csrf_header');

    var state = {};
    var currentRoomId = null;
    var gameStatus = null;
    var exitUnlocked = false;
    var completedPuzzleIds = [];
    var collectedItems = [];
    var activeStageIds = [];
    var version = 0;
    var inventoryLoaded = false;
    var inventoryRequest = 0;
    var listeners = [];
    var source = null;
    var objectMessage = document.getElementById('object-interaction-message');

    function renderItems() {
        var controls = document.querySelectorAll('.object-interaction');
        Array.prototype.forEach.call(controls, function (control) {
            var itemId = control.getAttribute('data-object-id');
            var pickedUp = state['inventory.' + itemId] === 'true';
            control.querySelector('[data-object-action="pickup"]').disabled = pickedUp;
        });
        if (!inventoryLoaded) {
            renderLocalInventory();
        }
    }

    // Fallback used until the server's inventory view (US-027) has been loaded: room items from the local state.
    function renderLocalInventory() {
        var inventoryList = document.getElementById('shared-inventory-list');
        if (!inventoryList) {
            return;
        }
        inventoryList.textContent = '';
        Object.keys(state).filter(function (key) {
            return key.indexOf('inventory.') === 0 && state[key] === 'true';
        }).forEach(function (key) {
            var item = document.createElement('li');
            item.textContent = itemDisplayName(key.substring('inventory.'.length));
            inventoryList.appendChild(item);
        });
    }

    // US-027: the inventory of the session, as computed by the server (room items and key items).
    function renderInventory(view) {
        var inventoryList = document.getElementById('shared-inventory-list');
        if (!inventoryList) {
            return;
        }
        inventoryList.textContent = '';
        var items = view && Array.isArray(view.items) ? view.items : [];
        if (items.length === 0) {
            var empty = document.createElement('li');
            empty.textContent = 'Δεν έχει συλλεχθεί κανένα αντικείμενο ακόμα.';
            inventoryList.appendChild(empty);
            return;
        }
        items.forEach(function (entry) {
            var item = document.createElement('li');
            item.textContent = entry.displayName + (entry.kind === 'KEY_ITEM' ? ' (κλειδί)' : '');
            inventoryList.appendChild(item);
        });
    }

    function refreshInventory() {
        if (!sessionId || !document.getElementById('shared-inventory-list')) {
            return;
        }
        var request = ++inventoryRequest;
        fetch('/game-sessions/' + encodeURIComponent(sessionId) + '/inventory', {
            headers: {'Accept': 'application/json'},
            credentials: 'same-origin'
        }).then(function (response) {
            if (!response.ok) {
                throw new Error('HTTP ' + response.status);
            }
            return response.json();
        }).then(function (view) {
            if (request !== inventoryRequest) {
                return; // a newer request is already in flight
            }
            inventoryLoaded = true;
            renderInventory(view);
        }).catch(function () {
            if (request !== inventoryRequest) {
                return;
            }
            inventoryLoaded = false;
            renderLocalInventory();
        });
    }

    function itemDisplayName(itemId) {
        var controls = document.querySelectorAll('.object-interaction');
        for (var index = 0; index < controls.length; index++) {
            if (controls[index].getAttribute('data-object-id') === itemId) {
                return controls[index].getAttribute('data-display-name') || humanizeItemId(itemId);
            }
        }
        return humanizeItemId(itemId);
    }

    function humanizeItemId(itemId) {
        return itemId.split(/[-_.]+/).filter(Boolean).map(function (part) {
            return part.charAt(0).toUpperCase() + part.substring(1);
        }).join(' ');
    }

    function metaContent(name) {
        var meta = document.querySelector('meta[name="' + name + '"]');
        return meta ? meta.getAttribute('content') : null;
    }

    function setStatus(text) {
        if (statusElement) {
            statusElement.textContent = text;
        }
    }

    function render() {
        if (stageStatusElement) {
            var names = activeStageIds.map(function (id) {
                return STAGE_NAMES[id] || id;
            });
            stageStatusElement.textContent = names.length
                ? 'Ενεργοποιημένα στάδια: ' + names.join(', ')
                : 'Δεν έχει ενεργοποιηθεί ακόμα επόμενο στάδιο.';
        }
        if (exitStatusElement) {
            exitStatusElement.textContent = exitUnlocked
                ? 'Η έξοδος ξεκλειδώθηκε για όλη την ομάδα!'
                : 'Η έξοδος είναι κλειδωμένη. Λύστε το σεντούκι για να αποκτήσετε το κλειδί.';
        }
        if (!listElement) {
            return;
        }
        listElement.textContent = '';
        Object.keys(state).forEach(function (key) {
            if (key.indexOf('inventory.') === 0) return;
            var item = document.createElement('li');
            item.textContent = key + ' = ' + state[key];
            listElement.appendChild(item);
        });
    }

    function notify(update) {
        listeners.forEach(function (listener) {
            listener(update, state);
        });
    }

    function publishExitState() {
        window.dispatchEvent(new CustomEvent('escapehub:exit-state', {
            detail: {exitUnlocked: exitUnlocked}
        }));
        window.dispatchEvent(new CustomEvent('escapehub:progress'));
    }

    function onSnapshot(event) {
        var snapshot = JSON.parse(event.data);
        var snapshotVersion = Number(snapshot.version) || 0;
        if (snapshotVersion < version) {
            return; // a newer update arrived before this snapshot
        }
        state = Object.assign({}, snapshot.attributes || {});
        renderItems();
        refreshInventory();
        currentRoomId = snapshot.currentRoomId || null;
        gameStatus = snapshot.status || null;
        exitUnlocked = snapshot.exitUnlocked === true;
        completedPuzzleIds = Array.isArray(snapshot.completedPuzzleIds) ? snapshot.completedPuzzleIds : [];
        collectedItems = Array.isArray(snapshot.collectedItems) ? snapshot.collectedItems : [];
        activeStageIds = Array.isArray(snapshot.activeStageIds) ? snapshot.activeStageIds : [];
        version = snapshotVersion;
        render();
        publishExitState();
        setStatus('Συγχρονισμός: συνδεδεμένος (έκδοση ' + version + ')');
    }

    function onUpdate(event) {
        var update = JSON.parse(event.data);
        if (update.version <= version) {
            return; // already included in the snapshot or already applied
        }
        version = update.version;
        if (update.key === 'game.currentRoomId') {
            currentRoomId = update.value;
        } else if (update.key === 'game.status') {
            gameStatus = update.value;
        } else if (update.key === 'game.exitUnlocked') {
            exitUnlocked = update.value === 'true';
        } else {
            state[update.key] = update.value;
            if (update.key.indexOf('inventory.') === 0) renderItems();
            if (update.key.indexOf('inventory.') === 0 || update.key.indexOf('progress.items.') === 0) {
                refreshInventory();
            }
            if (update.key.indexOf('progress.puzzles.') === 0 && update.value === 'true') {
                var puzzleId = update.key.substring('progress.puzzles.'.length);
                if (completedPuzzleIds.indexOf(puzzleId) === -1) {
                    completedPuzzleIds.push(puzzleId);
                }
            } else if (update.key.indexOf('progress.items.') === 0) {
                var item = update.key.substring('progress.items.'.length);
                if (update.value === 'true') {
                    if (collectedItems.indexOf(item) === -1) {
                        collectedItems.push(item);
                    }
                } else if (update.value === 'false') {
                    var itemIndex = collectedItems.indexOf(item);
                    if (itemIndex !== -1) {
                        collectedItems.splice(itemIndex, 1);
                    }
                }
            } else if (update.key.indexOf('progress.stages.') === 0 && update.value === 'true') {
                var stageId = update.key.substring('progress.stages.'.length);
                if (activeStageIds.indexOf(stageId) === -1) {
                    activeStageIds.push(stageId);
                }
            }
        }
        render();
        publishExitState();
        setStatus('Συγχρονισμός: συνδεδεμένος (έκδοση ' + version + ')');
        notify(update);
    }

    function connect() {
        if (!sessionId || typeof EventSource === 'undefined') {
            setStatus('Συγχρονισμός: μη διαθέσιμος');
            return;
        }
        source = new EventSource('/game-sessions/' + encodeURIComponent(sessionId) + '/events');
        source.addEventListener('snapshot', onSnapshot);
        source.addEventListener('update', onUpdate);
        source.onerror = function () {
            // The browser reconnects automatically and the server sends a fresh snapshot.
            setStatus('Συγχρονισμός: επανασύνδεση...');
        };
    }

    function send(key, value) {
        var headers = {'Content-Type': 'application/x-www-form-urlencoded'};
        if (csrfToken && csrfHeader) {
            headers[csrfHeader] = csrfToken;
        }
        return fetch('/game-sessions/' + encodeURIComponent(sessionId) + '/state', {
            method: 'POST',
            headers: headers,
            body: 'key=' + encodeURIComponent(key) + '&value=' + encodeURIComponent(value)
        }).then(function (response) {
            return response.json().then(function (body) {
                if (!response.ok) {
                    throw new Error(body.error || 'Η αλλαγή απορρίφθηκε.');
                }
                return body;
            });
        });
    }

    window.EscapeHubSharedState = {
        send: send,
        onUpdate: function (listener) {
            listeners.push(listener);
        },
        current: function () {
            return {
                version: version,
                currentRoomId: currentRoomId,
                status: gameStatus,
                exitUnlocked: exitUnlocked,
                completedPuzzleIds: completedPuzzleIds.slice(),
                collectedItems: collectedItems.slice(),
                activeStageIds: activeStageIds.slice(),
                values: Object.assign({}, state)
            };
        }
    };

    document.addEventListener('click', function (event) {
        var control = event.target.closest('.object-interaction');
        if (control) {
            var action = event.target.getAttribute('data-object-action');
            if (!action) return;
            sendObjectInteraction(control.getAttribute('data-object-id'), action)
                .catch(function (error) { if (objectMessage) objectMessage.textContent = error.message; });
        }
    });

    function sendObjectInteraction(objectId, action) {
        var headers = {'Content-Type': 'application/x-www-form-urlencoded'};
        if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
        return fetch('/game-sessions/' + encodeURIComponent(sessionId) + '/objects/'
            + encodeURIComponent(objectId) + '/interactions', {
            method: 'POST', headers: headers, body: 'action=' + encodeURIComponent(action)
        }).then(function (response) {
            return response.json().then(function (body) {
                if (!response.ok) throw new Error(body.error || 'Interaction rejected');
                if (objectMessage) objectMessage.textContent = 'Interaction accepted';
                return body;
            });
        });
    }

    connect();
})();