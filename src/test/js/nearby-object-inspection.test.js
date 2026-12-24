'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');
const componentPath = path.join(__dirname, '../../main/resources/static/js/nearby-object-inspection.js');
const componentSource = fs.readFileSync(componentPath, 'utf8');

function createHarness(initialPosition) {
    const prompt = { hidden: true, textContent: '', className: '' };
    const focusCalls = [];
    const actionCalls = [];
    let keydownHandler, intervalHandler, closeHandler, dialogClickHandler;
    let playerPosition = initialPosition || { x: 293, y: 223 };
    const canvas = { insertAdjacentElement(position, element) {
        assert.equal(position, 'afterend'); assert.equal(element, prompt);
    }};
    const dialog = {
        open: false,
        addEventListener(name, handler) { assert.equal(name, 'click'); dialogClickHandler = handler; },
        showModal() { this.open = true; },
        close() { this.open = false; }
    };
    const closeButton = { addEventListener(name, handler) {
        assert.equal(name, 'click'); closeHandler = handler;
    }};
    const elements = {
        'room-canvas': canvas, 'object-inspection-dialog': dialog,
        'close-inspection-dialog': closeButton,
        'inspection-object-name': { textContent: '' },
        'inspection-object-description': { textContent: '' }
    };
    const document = {
        getElementById(id) { return elements[id] || null; },
        createElement(tag) { assert.equal(tag, 'div'); return prompt; }
    };
    const window = {
        escapeHubGetPlayerPosition() { return playerPosition; },
        EscapeHubFocusPuzzle(id) { focusCalls.push(id); return true; },
        EscapeHubSubmitPuzzleAction(id, action) { actionCalls.push([id, action]); return true; },
        addEventListener(name, handler) { assert.equal(name, 'keydown'); keydownHandler = handler; },
        setInterval(handler, delay) { assert.equal(delay, 100); intervalHandler = handler; return 1; }
    };
    vm.runInNewContext(componentSource, { document, window, encodeURIComponent, Math });
    const instance = new window.NearbyObjectInspection();
    return {
        dialog, instance, prompt, focusCalls, actionCalls,
        keydown(code, target, shiftKey) {
            let prevented = false;
            keydownHandler({ code, target: target || null, shiftKey: shiftKey === true,
                preventDefault() { prevented = true; } });
            return prevented;
        },
        setPlayerPosition(position) { playerPosition = position; },
        updatePrompt() { intervalHandler(); },
        closeButtonClick() { closeHandler(); },
        dialogClick(target) { dialogClickHandler({ target }); }
    };
}

test('shows the element-puzzle prompt near the notebook', () => {
    const h = createHarness();
    assert.equal(h.prompt.hidden, false);
    assert.equal(h.prompt.textContent, 'E — Άνοιγμα παζλ στοιχείων');
});
test('shows the historical-image puzzle prompt near the computer', () => {
    const h = createHarness({ x: 780, y: 520 });
    assert.equal(h.prompt.textContent, 'E — Άνοιγμα εικόνων Wikimedia · Shift+E — Σταθμός ανατολικό');
});
test('hides the prompt when the player moves away', () => {
    const h = createHarness();
    h.setPlayerPosition({ x: 480, y: 490 }); h.updatePrompt();
    assert.equal(h.prompt.hidden, true);
});
test('pressing E near the notebook focuses Puzzle 1', () => {
    const h = createHarness();
    assert.equal(h.keydown('KeyE'), true);
    assert.deepEqual(h.focusCalls, ['element-sequence']);
});
test('pressing E near the power console focuses Puzzle 4', () => {
    const h = createHarness({ x: 480, y: 365 });
    h.keydown('KeyE');
    assert.deepEqual(h.focusCalls, ['switch-sequence']);
});
test('Shift+E at a physical station submits that station in the team puzzle', () => {
    const h = createHarness({ x: 260, y: 420 });
    h.keydown('KeyE', null, true);
    assert.deepEqual(h.actionCalls, [['triad-keys', 'west-station']]);
});
test('pressing E away from a puzzle does nothing', () => {
    const h = createHarness({ x: 480, y: 490 });
    h.keydown('KeyE');
    assert.deepEqual(h.focusCalls, []);
    assert.deepEqual(h.actionCalls, []);
});
test('pressing E while typing does not activate a puzzle', () => {
    const h = createHarness();
    h.keydown('KeyE', { tagName: 'INPUT' });
    assert.deepEqual(h.focusCalls, []);
});
test('the close button closes the inspection dialog', () => {
    const h = createHarness();
    h.dialog.open = true; h.closeButtonClick();
    assert.equal(h.dialog.open, false);
});
test('clicking the dialog backdrop closes the inspection dialog', () => {
    const h = createHarness();
    h.dialog.open = true; h.dialogClick(h.dialog);
    assert.equal(h.dialog.open, false);
});
