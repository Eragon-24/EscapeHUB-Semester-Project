'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const jsDir = path.join(__dirname, '../../main/resources/static/js');

function loadInteractions(fetchStub) {
    const sandbox = {
        window: { fetch: fetchStub },
        document: {
            querySelector: (selector) => {
                if (selector === 'meta[name="_csrf"]') {
                    return { getAttribute: () => 'test-csrf-token' };
                }
                if (selector === 'meta[name="_csrf_header"]') {
                    return { getAttribute: () => 'X-CSRF-TOKEN' };
                }
                return null;
            }
        }
    };
    vm.createContext(sandbox);
    vm.runInContext(
        fs.readFileSync(path.join(jsDir, 'room2-interactions.js'), 'utf8'),
        sandbox
    );
    return sandbox.window.EscapeHubRoom2Interactions;
}

test('Room 2 maps all 4 Room 1 handoff clues and 1 Room 3 cross-room hint', () => {
    const api = loadInteractions(() => Promise.reject(new Error('unexpected fetch')));

    assert.equal(api.getClueForHint('hint-elements').evidenceId, 'ROOM2_ELEMENT_SEQUENCE_CLUE');
    assert.equal(api.getClueForHint('hint-historical').evidenceId, 'ROOM2_HISTORICAL_IMAGES_CLUE');
    assert.equal(api.getClueForHint('hint-switches').evidenceId, 'ROOM2_SWITCH_SEQUENCE_CLUE');
    assert.equal(api.getClueForHint('hint-caesar').evidenceId, 'ROOM2_CAESAR_SECRET_CLUE');
    assert.equal(api.getClueForHint('hint-room3-link').evidenceId, 'ROOM2_ROOM3_ARCHIVE_LINK');
    assert.equal(api.getClueForHint('unknown-hint'), null);
});

test('Room 2 puzzle slots map to Room 2 puzzle IDs and never to Room 1 puzzle IDs', () => {
    const api = loadInteractions(() => Promise.reject(new Error('unexpected fetch')));
    const puzzleIds = Object.values(api.puzzleSlots).map((slot) => slot.puzzleId);

    assert.deepEqual(puzzleIds.sort(), [
        'room2-containment-code',
        'room2-microscope-sample',
        'room2-specimen-cipher'
    ]);
    ['element-sequence', 'historical-images', 'switch-sequence', 'caesar-secret'].forEach((id) => {
        assert.ok(!puzzleIds.includes(id), `Room 1 puzzle ${id} must not be registered in Room 2`);
    });
});

test('recordClueToJournal posts eligible Room 2 clue with CSRF header', async () => {
    let capturedUrl = null;
    let capturedOptions = null;
    const api = loadInteractions((url, options) => {
        capturedUrl = url;
        capturedOptions = options;
        return Promise.resolve({
            status: 201,
            ok: true,
            json: () => Promise.resolve({ evidenceId: 'ROOM2_CAESAR_SECRET_CLUE' })
        });
    });

    const result = await api.recordClueToJournal('ABC123', 'hint-caesar');

    assert.equal(capturedUrl, '/game-sessions/ABC123/journal');
    assert.equal(capturedOptions.method, 'POST');
    assert.equal(capturedOptions.headers['X-CSRF-TOKEN'], 'test-csrf-token');
    assert.deepEqual(JSON.parse(capturedOptions.body), { evidenceId: 'ROOM2_CAESAR_SECRET_CLUE' });
    assert.equal(result.recorded, true);
    assert.equal(result.duplicate, false);
});

test('submitRoom2Puzzle posts answer to the backend puzzle endpoint', async () => {
    let capturedUrl = null;
    let capturedOptions = null;
    const api = loadInteractions((url, options) => {
        capturedUrl = url;
        capturedOptions = options;
        return Promise.resolve({
            status: 200,
            ok: true,
            json: () => Promise.resolve({ status: 'ACCEPTED', message: 'OK' })
        });
    });

    const result = await api.submitRoom2Puzzle('session-42', 'slot-cipher', 'SERUM');

    assert.equal(capturedUrl, '/game-sessions/session-42/puzzles/room2-specimen-cipher/answer');
    assert.equal(capturedOptions.method, 'POST');
    assert.equal(capturedOptions.headers['X-CSRF-TOKEN'], 'test-csrf-token');
    assert.equal(capturedOptions.body, 'answer=SERUM');
    assert.equal(result.status, 'ACCEPTED');
});

test('enterRoom2 moves the active game session into Room 2 with CSRF protection', async () => {
    let capturedUrl = null;
    let capturedOptions = null;
    const api = loadInteractions((url, options) => {
        capturedUrl = url;
        capturedOptions = options;
        return Promise.resolve({
            ok: true,
            json: () => Promise.resolve({ sessionId: 'session-42', currentRoomId: 'room-2' })
        });
    });
    test('room2-preview.html loads room2-interactions.js and room2-preview.js invokes its handlers', () => {
        const staticDir = path.join(__dirname, '../../main/resources/static');
        const html = fs.readFileSync(path.join(staticDir, 'room2-preview.html'), 'utf8');
        const previewJs = fs.readFileSync(path.join(jsDir, 'room2-preview.js'), 'utf8');

        assert.ok(html.includes('/js/room2-interactions.js'), 'room2-preview.html must load room2-interactions.js');
        assert.ok(
            html.indexOf('/js/room2-interactions.js') < html.indexOf('/js/room2-preview.js'),
            'room2-interactions.js must load before room2-preview.js'
        );
        assert.ok(previewJs.includes('recordClueToJournal('), 'room2-preview.js must wire hint spots to journal');
        assert.ok(previewJs.includes('submitRoom2Puzzle('), 'room2-preview.js must wire puzzle slots to submit');
    });
    test('room2-preview.html loads room2-interactions.js and room2-preview.js invokes its handlers', () => {
        const staticDir = path.join(__dirname, '../../main/resources/static');
        const html = fs.readFileSync(path.join(staticDir, 'room2-preview.html'), 'utf8');
        const previewJs = fs.readFileSync(path.join(jsDir, 'room2-preview.js'), 'utf8');

        assert.ok(html.includes('/js/room2-interactions.js'), 'room2-preview.html must load room2-interactions.js');
        assert.ok(
            html.indexOf('/js/room2-interactions.js') < html.indexOf('/js/room2-preview.js'),
            'room2-interactions.js must load before room2-preview.js'
        );
        assert.ok(previewJs.includes('recordClueToJournal('), 'room2-preview.js must wire hint spots to journal');
        assert.ok(previewJs.includes('submitRoom2Puzzle('), 'room2-preview.js must wire puzzle slots to submit');
    });

    const result = await api.enterRoom2('ABC123');

    assert.equal(capturedUrl, '/game-sessions/ABC123/game/room');
    assert.equal(capturedOptions.method, 'POST');
    assert.equal(capturedOptions.headers['X-CSRF-TOKEN'], 'test-csrf-token');
    assert.deepEqual(JSON.parse(capturedOptions.body), { roomId: 'room-2' });
    assert.equal(result.currentRoomId, 'room-2');
});
