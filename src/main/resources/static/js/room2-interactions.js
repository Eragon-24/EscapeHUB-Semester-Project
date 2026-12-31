/*
 * Room 2 clues (shared journal handoff for Room 1 & Room 3) and Room 2 puzzle bindings.
 *
 * Maps Room 2 hint spots to EvidenceCatalog IDs (POST /game-sessions/{joinCode}/journal),
 * Room 2 puzzle slots to backend PuzzleCatalog IDs
 * (POST /game-sessions/{sessionId}/puzzles/{puzzleId}/answer),
 * and supports transitioning the active session into room-2.
 */
(function (root) {
    'use strict';

    var HINT_CLUES = {
        'hint-elements': {
            evidenceId: 'ROOM2_ELEMENT_SEQUENCE_CLUE',
            targetRoom: 'room-1',
            targetPuzzle: 'element-sequence',
            furnitureId: 'chemical-cabinet',
            title: 'Λίστα Χημικών Στοιχείων (Δωμάτιο 2)',
            summary: 'Hydrogen -> Carbon -> Nitrogen -> Oxygen (ατομικοί αριθμοί στο Wikidata).'
        },
        'hint-historical': {
            evidenceId: 'ROOM2_HISTORICAL_IMAGES_CLUE',
            targetRoom: 'room-1',
            targetPuzzle: 'historical-images',
            furnitureId: 'archive-desk',
            title: 'Ιστορικές Εφευρέσεις (Δωμάτιο 2)',
            summary: 'Hans Lippershey telescope (1608), Newcomen engine (1712), '
                + 'Babbage Difference Engine (1822), ENIAC (1946).'
        },
        'hint-switches': {
            evidenceId: 'ROOM2_SWITCH_SEQUENCE_CLUE',
            targetRoom: 'room-1',
            targetPuzzle: 'switch-sequence',
            furnitureId: 'breaker-panel',
            title: 'Σειρά Συμβόλων Διακοπτών (Δωμάτιο 2)',
            summary: 'Sun -> Star -> Moon -> Lightning (Sun=1, Moon=2, Star=3, Lightning=4).'
        },
        'hint-caesar': {
            evidenceId: 'ROOM2_CAESAR_SECRET_CLUE',
            targetRoom: 'room-1',
            targetPuzzle: 'caesar-secret',
            furnitureId: 'symbol-board',
            title: 'Κρυπτογραφημένη Σημείωση (Δωμάτιο 2)',
            summary: 'Κρυπτοκείμενο VHFUHW — μετατόπιση Καίσαρα 3 γράμματα προς τα πίσω.'
        },
        'hint-room3-link': {
            evidenceId: 'ROOM2_ROOM3_ARCHIVE_LINK',
            targetRoom: 'room-3',
            targetPuzzle: 'archive-shelves',
            furnitureId: 'specimen-crates',
            title: 'Δελτίο Μεταφοράς Αρχείου (Δωμάτιο 2 -> Δωμάτιο 3)',
            summary: 'Κωδικός παρτίδας SPEC-204 για τα ράφια αρχείου του Δωματίου 3.'
        }
    };

    var PUZZLE_SLOTS = {
        'slot-containment': {
            puzzleId: 'room2-containment-code',
            furnitureId: 'containment-console',
            title: 'Κονσόλα Περιορισμού',
            prompt: 'Η κονσόλα περιορισμού δείχνει τρεις δεξαμενές σε πίεση 4 bar, 2 bar και 7 bar. '
                + 'Εισαγάγετε τον 3-ψήφιο κωδικό σταθεροποίησης.'
        },
        'slot-cipher': {
            puzzleId: 'room2-specimen-cipher',
            furnitureId: 'cipher-workbench',
            title: 'Πάγκος Αποκωδικοποίησης',
            prompt: 'Η ετικέτα δείγματος στον πάγκο γράφει VHUXP με μετατόπιση Καίσαρα +3. '
                + 'Αποκρυπτογραφήστε τη λέξη μετακινώντας κάθε γράμμα 3 θέσεις πίσω (5 λατινικά γράμματα).'
        },
        'slot-microscope': {
            puzzleId: 'room2-microscope-sample',
            furnitureId: 'microscope-station',
            title: 'Σταθμός Μικροσκοπίου',
            prompt: 'Το δείγμα στο μικροσκόπιο αντιστοιχεί στον κωδικό παρτίδας από το δελτίο '
                + 'μεταφοράς των κιβωτίων (Δωμάτιο 2 -> Δωμάτιο 3). Εισαγάγετε τον κωδικό (μορφή SPEC-XXX).'
        }
    };

    function getCsrfHeaders(contentType) {
        var headers = { 'Content-Type': contentType, 'Accept': 'application/json' };
        if (typeof document !== 'undefined') {
            var tokenMeta = document.querySelector('meta[name="_csrf"]');
            var headerMeta = document.querySelector('meta[name="_csrf_header"]');
            if (tokenMeta && headerMeta) {
                headers[headerMeta.getAttribute('content')] = tokenMeta.getAttribute('content');
            } else {
                var csrfInput = document.querySelector('input[name="_csrf"]');
                if (csrfInput && csrfInput.value) {
                    headers['X-CSRF-TOKEN'] = csrfInput.value;
                }
            }
        }
        return headers;
    }

    function getClueForHint(hintId) {
        return HINT_CLUES[hintId] || null;
    }

    function getPuzzleForSlot(slotId) {
        return PUZZLE_SLOTS[slotId] || null;
    }

    function recordClueToJournal(joinCode, hintId) {
        var clue = getClueForHint(hintId);
        if (!joinCode || !clue) {
            return Promise.reject(new Error('Invalid join code or Room 2 hint id.'));
        }
        var url = '/game-sessions/' + encodeURIComponent(joinCode) + '/journal';
        return root.fetch(url, {
            method: 'POST',
            credentials: 'same-origin',
            headers: getCsrfHeaders('application/json'),
            body: JSON.stringify({ evidenceId: clue.evidenceId })
        }).then(function (response) {
            return response.json().then(function (body) {
                if (response.status === 201 || response.status === 409) {
                    return {
                        recorded: response.status === 201,
                        duplicate: response.status === 409,
                        evidenceId: clue.evidenceId,
                        body: body
                    };
                }
                throw new Error(body.error || 'Αδυναμία καταχώρησης στοιχείου στο κοινό ημερολόγιο.');
            });
        });
    }

    function submitRoom2Puzzle(sessionId, slotId, answer) {
        var slot = getPuzzleForSlot(slotId);
        if (!sessionId || !slot) {
            return Promise.reject(new Error('Invalid session id or Room 2 puzzle slot id.'));
        }
        var url = '/game-sessions/' + encodeURIComponent(sessionId)
            + '/puzzles/' + encodeURIComponent(slot.puzzleId) + '/answer';
        return root.fetch(url, {
            method: 'POST',
            credentials: 'same-origin',
            headers: getCsrfHeaders('application/x-www-form-urlencoded'),
            body: 'answer=' + encodeURIComponent(answer == null ? '' : String(answer))
        }).then(function (response) {
            return response.json().then(function (body) {
                if (!response.ok) {
                    throw new Error(body.error || 'Η υποβολή απάντησης δεν έγινε δεκτή.');
                }
                return body;
            });
        });
    }

    function enterRoom2(joinCode) {
        if (!joinCode) {
            return Promise.reject(new Error('Invalid join code.'));
        }
        var url = '/game-sessions/' + encodeURIComponent(joinCode) + '/game/room';
        return root.fetch(url, {
            method: 'POST',
            credentials: 'same-origin',
            headers: getCsrfHeaders('application/json'),
            body: JSON.stringify({ roomId: 'room-2' })
        }).then(function (response) {
            return response.json().then(function (body) {
                if (!response.ok) {
                    throw new Error(body.error || 'Αδυναμία εισόδου στο Δωμάτιο 2.');
                }
                return body;
            });
        });
    }

    root.EscapeHubRoom2Interactions = {
        hintClues: HINT_CLUES,
        puzzleSlots: PUZZLE_SLOTS,
        getClueForHint: getClueForHint,
        getPuzzleForSlot: getPuzzleForSlot,
        recordClueToJournal: recordClueToJournal,
        submitRoom2Puzzle: submitRoom2Puzzle,
        enterRoom2: enterRoom2
    };
})(typeof window !== 'undefined' ? window : globalThis);