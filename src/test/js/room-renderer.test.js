'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const rendererPath = path.join(
    __dirname,
    '../../main/resources/static/js/room-renderer.js'
);

function loadRenderer() {
    const sandbox = { window: {} };
    vm.createContext(sandbox);
    vm.runInContext(fs.readFileSync(rendererPath, 'utf8'), sandbox);
    return sandbox.window.EscapeHubRoomRenderer;
}

const renderer = loadRenderer();

test('sorts depth items from back to front', () => {
    const items = [
        { id: 'front', depth: 300, draw() {} },
        { id: 'back', depth: 100, draw() {} },
        { id: 'middle', depth: 200, draw() {} }
    ];

    const sorted = renderer.sortByDepth(items);

    assert.deepEqual(
        sorted.map((item) => item.id),
        ['back', 'middle', 'front']
    );
});

test('preserves insertion order when depth values are equal', () => {
    const items = [
        { id: 'first', depth: 200, draw() {} },
        { id: 'second', depth: 200, draw() {} },
        { id: 'third', depth: 200, draw() {} }
    ];

    assert.deepEqual(
        renderer.sortByDepth(items).map((item) => item.id),
        ['first', 'second', 'third']
    );
});

test('does not mutate the original depth items array', () => {
    const items = [
        { id: 'front', depth: 300, draw() {} },
        { id: 'back', depth: 100, draw() {} }
    ];
    const originalOrder = items.map((item) => item.id);

    renderer.sortByDepth(items);

    assert.deepEqual(items.map((item) => item.id), originalOrder);
});

test('renders all layers and depth items in the expected order', () => {
    const calls = [];
    const context = {};

    const layers = {
        drawBackground() {
            calls.push('background');
        },
        drawFloor() {
            calls.push('floor');
        },
        drawBack() {
            calls.push('back');
        },
        getDepthItems() {
            calls.push('get-depth-items');
            return [
                {
                    id: 'player-front',
                    depth: 300,
                    draw() {
                        calls.push('player-front');
                    }
                },
                {
                    id: 'table-back',
                    depth: 100,
                    draw() {
                        calls.push('table-back');
                    }
                },
                {
                    id: 'player-middle',
                    depth: 200,
                    draw() {
                        calls.push('player-middle');
                    }
                }
            ];
        },
        drawForeground() {
            calls.push('foreground');
        },
        drawEffects() {
            calls.push('effects');
        },
        drawOverlay() {
            calls.push('overlay');
        }
    };

    renderer.renderFrame(context, layers);

    assert.deepEqual(calls, [
        'background',
        'floor',
        'back',
        'get-depth-items',
        'table-back',
        'player-middle',
        'player-front',
        'foreground',
        'effects',
        'overlay'
    ]);
});

test('returns the sorted depth items after rendering', () => {
    const items = [
        { id: 'front', depth: 20, draw() {} },
        { id: 'back', depth: 10, draw() {} }
    ];

    const result = renderer.renderFrame({}, { depthItems: items });

    assert.deepEqual(
        result.map((item) => item.id),
        ['back', 'front']
    );
});

test('sorts legacy objects, new furniture and players in one depth list', () => {
    const calls = [];
    const items = [
        { id: 'local-player', depth: 310, draw() { calls.push('local-player'); } },
        { id: 'legacy-chest', depth: 305, draw() { calls.push('legacy-chest'); } },
        { id: 'new-crates', depth: 555, draw() { calls.push('new-crates'); } },
        { id: 'legacy-bench-group', depth: 290, draw() { calls.push('legacy-bench-group'); } },
        { id: 'remote-player', depth: 275, draw() { calls.push('remote-player'); } }
    ];
    const ordered = renderer.renderFrame({}, { depthItems: items });
    assert.deepEqual(ordered.map((item) => item.id),
        ['remote-player', 'legacy-bench-group', 'legacy-chest', 'local-player', 'new-crates']);
    assert.deepEqual(calls, ordered.map((item) => item.id));
});

test('allows an empty frame without depth items', () => {
    assert.equal(renderer.renderFrame({}, {}).length, 0);
});

test('rejects depth items without a finite depth', () => {
    assert.throws(
        () => renderer.sortByDepth([{ id: 'invalid', draw() {} }]),
        /finite depth/
    );
});

test('rejects depth items without a draw function', () => {
    assert.throws(
        () => renderer.sortByDepth([{ id: 'invalid', depth: 100 }]),
        /draw function/
    );
});

test('rejects a missing rendering context', () => {
    assert.throws(
        () => renderer.renderFrame(null, {}),
        /rendering context/
    );
});
