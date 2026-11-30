'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const componentPath = path.join(__dirname, '../../main/resources/static/js/shared-state.js');
const componentSource = fs.readFileSync(componentPath, 'utf8');

function createHarness() {
    const statusElement = { textContent: '' };
    const exitStatusElement = { textContent: '' };
    const listElement = {
        children: [],
        textContent: '',
        appendChild(child) {
            this.children.push(child);
        }
    };
    const card = {
        getAttribute(name) {
            return name === 'data-session-id' ? 'sess-123' : null;
        }
    };
    const elements = {
        'shared-state-card': card,
        'shared-state-status': statusElement,
        'shared-state-list': listElement,
        'exit-status': exitStatusElement
    };

    const sseListeners = {};
    class MockEventSource {
        constructor(url) {
            this.url = url;
        }
        addEventListener(type, handler) {
            sseListeners[type] = handler;
        }
    }

    class MockCustomEvent {
        constructor(type, init) {
            this.type = type;
            this.detail = init ? init.detail : undefined;
        }
    }

    const document = {
        getElementById(id) {
            return elements[id] || null;
        },
        querySelector() {
            return null;
        },
        querySelectorAll() {
            return [];
        },
        createElement() {
            return { textContent: '' };
        },
        addEventListener() {}
    };

    const window = {
        dispatchEvent() {}
    };

    vm.runInNewContext(componentSource, {
        document,
        window,
        EventSource: MockEventSource,
        CustomEvent: MockCustomEvent,
        fetch: async () => {
            throw new Error('unexpected fetch');
        },
        encodeURIComponent
    });

    return {
        sharedState: window.EscapeHubSharedState,
        emitSnapshot(payload) {
            sseListeners.snapshot({ data: JSON.stringify(payload) });
        },
        emitUpdate(payload) {
            sseListeners.update({ data: JSON.stringify(payload) });
        }
    };
}

test('adds collected item when receiving progress.items.* update with value true', () => {
    const h = createHarness();
    h.emitSnapshot({
        version: 1,
        attributes: {},
        collectedItems: ['OFFICE_KEY']
    });

    h.emitUpdate({
        version: 2,
        key: 'progress.items.STORAGE_KEY',
        value: 'true'
    });

    assert.deepEqual(Array.from(h.sharedState.current().collectedItems), ['OFFICE_KEY', 'STORAGE_KEY']);
});

test('removes consumed item from collectedItems when receiving progress.items.* update with value false', () => {
    const h = createHarness();
    h.emitSnapshot({
        version: 1,
        attributes: {},
        collectedItems: ['STORAGE_KEY', 'OFFICE_KEY']
    });

    h.emitUpdate({
        version: 2,
        key: 'progress.items.STORAGE_KEY',
        value: 'false'
    });

    assert.deepEqual(Array.from(h.sharedState.current().collectedItems), ['OFFICE_KEY']);
});