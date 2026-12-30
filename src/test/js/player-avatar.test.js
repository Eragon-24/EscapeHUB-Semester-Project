'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const jsDir = path.join(__dirname, '../../main/resources/static/js');

function loadAvatar() {
    const sandbox = { window: {} };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(path.join(jsDir, 'player-avatar.js'), 'utf8'), sandbox);
    return sandbox.window.EscapeHubPlayerAvatar;
}

/** A canvas context that records what is drawn and checks that save/restore stay balanced. */
function recordingContext() {
    const calls = [];
    let depth = 0;
    const ctx = new Proxy({}, {
        get(target, name) {
            if (name in target) {
                return target[name];
            }
            if (name === 'measureText') {
                return (text) => ({ width: text.length * 7 });
            }
            return (...args) => {
                if (name === 'save') depth++;
                if (name === 'restore') depth--;
                calls.push({ name, args });
            };
        },
        set(target, name, value) {
            target[name] = value;
            calls.push({ name: 'set:' + String(name), args: [value] });
            return true;
        }
    });
    return { ctx, calls, depth: () => depth };
}

const avatar = loadAvatar();

test('the model keeps the collision radius of the movement code', () => {
    assert.equal(avatar.RADIUS, 18);
});

test('the same username always gets the same colour, and the local player is always teal', () => {
    assert.deepEqual({ ...avatar.colorsFor('maria') }, { ...avatar.colorsFor('MARIA') });
    assert.equal(avatar.colorsFor('anyone', true).body, '#2a9d8f');
    const remoteBodies = ['alice', 'bob', 'carol', 'dave', 'erin', 'frank', 'grace', 'heidi']
        .map((name) => avatar.colorsFor(name).body);
    assert.ok(!remoteBodies.includes('#2a9d8f'), 'a remote player never looks like the local one');
    assert.ok(new Set(remoteBodies).size > 1, 'different players get different colours');
});

test('the facing follows the last movement step', () => {
    assert.equal(avatar.facingFor(-12, 0, 'down'), 'left');
    assert.equal(avatar.facingFor(12, 0, 'down'), 'right');
    assert.equal(avatar.facingFor(0, -12, 'down'), 'up');
    assert.equal(avatar.facingFor(0, 12, 'up'), 'down');
    assert.equal(avatar.facingFor(0, 0, 'left'), 'left', 'no step keeps the previous facing');
    assert.equal(avatar.facingFor(0, 0, 'sideways'), 'down');
});

test('drawing a player in every facing draws the label and leaves the canvas state as it was', () => {
    ['down', 'up', 'left', 'right', undefined].forEach((facing) => {
        const recorder = recordingContext();
        avatar.draw(recorder.ctx, 300, 300, { name: 'maria', facing });
        assert.equal(recorder.depth(), 0, 'save/restore balanced');
        const texts = recorder.calls.filter((call) => call.name === 'fillText').map((call) => call.args[0]);
        assert.deepEqual(texts, ['maria']);
    });
});

test('the local player is labelled "Εσύ" unless the room gives another label', () => {
    const local = recordingContext();
    avatar.draw(local.ctx, 100, 100, { local: true, name: 'mario' });
    assert.deepEqual(local.calls.filter((c) => c.name === 'fillText').map((c) => c.args[0]), ['Εσύ']);

    const unlabelled = recordingContext();
    avatar.draw(unlabelled.ctx, 100, 100, { local: true, label: '' });
    assert.equal(unlabelled.calls.filter((c) => c.name === 'fillText').length, 0);
});
