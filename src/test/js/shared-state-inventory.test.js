'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const componentPath = path.join(__dirname, '../../main/resources/static/js/shared-state.js');
const componentSource = fs.readFileSync(componentPath, 'utf8');

function createHarness(fetchImpl) {
    const inventoryList = {
        children: [],
        set textContent(value) {
            if (value === '') {
                this.children = [];
            }
        },
        appendChild(child) {
            this.children.push(child);
        }
    };
    const elements = {
        'shared-state-card': { getAttribute: (name) => (name === 'data-session-id' ? 'sess-123' : null) },
        'shared-state-status': { textContent: '' },
        'shared-inventory-list': inventoryList
    };
    const sseListeners = {};
    const fetchedUrls = [];
    class MockEventSource {
        addEventListener(type, handler) {
            sseListeners[type] = handler;
        }
    }
    const document = {
        getElementById: (id) => elements[id] || null,
        querySelector: () => null,
        querySelectorAll: () => [],
        createElement: () => ({ textContent: '' }),
        addEventListener() {}
    };
    vm.runInNewContext(componentSource, {
        document,
        window: { dispatchEvent() {} },
        EventSource: MockEventSource,
        CustomEvent: class { constructor(type, init) { this.type = type; this.detail = init && init.detail; } },
        fetch: (url) => {
            fetchedUrls.push(url);
            return fetchImpl(url);
        },
        encodeURIComponent
    });
    return {
        fetchedUrls,
        texts: () => inventoryList.children.map((child) => child.textContent),
        emitSnapshot: (payload) => sseListeners.snapshot({ data: JSON.stringify(payload) }),
        emitUpdate: (payload) => sseListeners.update({ data: JSON.stringify(payload) })
    };
}

const view = (items) => async () => ({ ok: true, json: async () => ({ items }) });
const settle = () => new Promise((resolve) => setImmediate(resolve));

test('shows the server inventory with room items and key items after the snapshot', async () => {
    const h = createHarness(view([
        { id: 'lab-notebook', displayName: 'Σημειωματάριο', kind: 'ROOM_ITEM' },
        { id: 'lab-key', displayName: 'Κλειδί εργαστηρίου', kind: 'KEY_ITEM' }
    ]));

    h.emitSnapshot({ version: 1, attributes: {}, collectedItems: ['LAB_KEY'] });
    await settle();

    assert.deepEqual(h.fetchedUrls, ['/game-sessions/sess-123/inventory']);
    assert.deepEqual(h.texts(), ['Σημειωματάριο', 'Κλειδί εργαστηρίου (κλειδί)']);
});

test('reloads the inventory when a key item is gained or consumed', async () => {
    const h = createHarness(view([]));
    h.emitSnapshot({ version: 1, attributes: {} });
    await settle();

    h.emitUpdate({ version: 2, key: 'progress.items.LAB_KEY', value: 'true' });
    h.emitUpdate({ version: 3, key: 'progress.items.LAB_KEY', value: 'false' });
    await settle();

    assert.equal(h.fetchedUrls.length, 3);
});

test('reloads the inventory when a room item is picked up', async () => {
    const h = createHarness(view([]));
    h.emitSnapshot({ version: 1, attributes: {} });
    await settle();

    h.emitUpdate({ version: 2, key: 'inventory.lab-notebook', value: 'true' });
    await settle();

    assert.equal(h.fetchedUrls.length, 2);
});

test('does not reload for unrelated state changes', async () => {
    const h = createHarness(view([]));
    h.emitSnapshot({ version: 1, attributes: {} });
    await settle();

    h.emitUpdate({ version: 2, key: 'lamp', value: 'on' });
    await settle();

    assert.equal(h.fetchedUrls.length, 1);
});

test('tells the player when nothing has been collected yet', async () => {
    const h = createHarness(view([]));

    h.emitSnapshot({ version: 1, attributes: {} });
    await settle();

    assert.deepEqual(h.texts(), ['Δεν έχει συλλεχθεί κανένα αντικείμενο ακόμα.']);
});

test('falls back to the local room items when the inventory request fails', async () => {
    const h = createHarness(async () => { throw new Error('offline'); });

    h.emitSnapshot({ version: 1, attributes: { 'inventory.lab-notebook': 'true' } });
    await settle();

    assert.deepEqual(h.texts(), ['Lab Notebook']);
});
