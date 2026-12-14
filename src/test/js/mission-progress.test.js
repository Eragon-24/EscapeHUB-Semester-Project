
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const componentPath = path.join(
    __dirname,
    '../../main/resources/static/js/mission-progress.js'
);
const componentSource = fs.readFileSync(componentPath, 'utf8');

function createElement() {
    return {
        textContent: '',
        disabled: false,
        value: 0,
        max: 0,
        children: [],
        listeners: {},

        appendChild(child) {
            this.children.push(child);
        },

        replaceChildren() {
            this.children = [];
        },

        addEventListener(type, handler) {
            this.listeners[type] = handler;
        }
    };
}

function createResponse(status, body) {
    return {
        ok: status >= 200 && status < 300,
        status,
        json: async () => body
    };
}

function createHarness(responses) {
    const responseQueue = [...responses];
    const requests = [];
    const elements = {};

    const ids = [
        'mission-progress-status',
        'mission-progress-summary',
        'mission-progress-bar',
        'mission-requirements-list',
        'mission-started-at',
        'mission-completed-at',
        'mission-duration',
        'mission-complete-button',
        'mission-completion-message'
    ];

    ids.forEach(id => {
        elements[id] = createElement();
    });

    elements['mission-complete-button'].disabled = true;

    elements['mission-progress-card'] = {
        dataset: {
            sessionId: 'sess-123'
        }
    };

    const document = {
        getElementById(id) {
            return elements[id] || null;
        },

        querySelector(selector) {
            if (selector === 'meta[name="_csrf"]') {
                return { content: 'test-csrf-token' };
            }

            if (selector === 'meta[name="_csrf_header"]') {
                return { content: 'X-CSRF-TOKEN' };
            }

            return null;
        },

        createElement() {
            return createElement();
        }
    };

    const windowListeners = {};

    const window = {
        addEventListener(type, handler) {
            windowListeners[type] = handler;
        },

        setInterval() {
            return 1;
        },

        clearInterval() {}
    };

    const fetch = async (url, options = {}) => {
        requests.push({ url, options });

        const next = responseQueue.shift();

        if (!next) {
            throw new Error(`Unexpected fetch request: ${url}`);
        }

        return createResponse(next.status, next.body);
    };

    vm.runInNewContext(componentSource, {
        document,
        window,
        fetch,
        console,
        encodeURIComponent
    });

    async function settle() {
        await new Promise(resolve => setImmediate(resolve));
    }

    return {
        elements,
        requests,
        settle,

        async completeMission() {
            return elements['mission-complete-button'].listeners.click();
        }
    };
}

function missionView(overrides = {}) {
    return {
        sessionId: 'sess-123',
        missionRunId: 'run-123',
        status: 'IN_PROGRESS',
        startedAt: '2026-12-14T10:00:00Z',
        completedAt: null,
        durationSeconds: null,
        missingRequirements: [
            'EXIT_UNLOCKED',
            'FINAL_OBJECTIVE'
        ],
        ...overrides
    };
}

test('renders mission progress and outstanding requirements', async () => {
    const h = createHarness([
        {
            status: 200,
            body: missionView()
        }
    ]);

    await h.settle();

    assert.equal(
        h.elements['mission-progress-status'].textContent,
        'Η αποστολή βρίσκεται σε εξέλιξη.'
    );

    assert.equal(
        h.elements['mission-progress-summary'].textContent,
        '0/2 βασικές προϋποθέσεις ολοκλήρωσης'
    );

    assert.equal(h.elements['mission-progress-bar'].value, 0);
    assert.equal(h.elements['mission-progress-bar'].max, 2);

    assert.equal(
        h.elements['mission-requirements-list'].children.length,
        2
    );

    assert.equal(
        h.elements['mission-complete-button'].disabled,
        true
    );

    assert.ok(
        h.elements['mission-started-at'].textContent.includes(
            'Έναρξη αποστολής'
        )
    );
});

test('enables completion when all requirements are satisfied', async () => {
    const h = createHarness([
        {
            status: 200,
            body: missionView({
                missingRequirements: []
            })
        }
    ]);

    await h.settle();

    assert.equal(
        h.elements['mission-progress-summary'].textContent,
        '2/2 βασικές προϋποθέσεις ολοκλήρωσης'
    );

    assert.equal(h.elements['mission-progress-bar'].value, 2);

    assert.equal(
        h.elements['mission-complete-button'].disabled,
        false
    );
});

test('submits completion with CSRF and displays completed duration', async () => {
    const completedMission = missionView({
        status: 'COMPLETED',
        completedAt: '2026-12-14T10:02:05Z',
        durationSeconds: 125,
        missingRequirements: []
    });

    const h = createHarness([
        {
            status: 200,
            body: missionView({
                missingRequirements: []
            })
        },
        {
            status: 200,
            body: {
                outcome: 'COMPLETED',
                mission: completedMission
            }
        },
        {
            status: 200,
            body: completedMission
        }
    ]);

    await h.settle();

    await h.completeMission();

    assert.equal(h.requests.length, 3);

    assert.ok(
        h.requests[1].url.endsWith('/mission/complete')
    );

    assert.equal(h.requests[1].options.method, 'POST');

    assert.equal(
        h.requests[1].options.credentials,
        'same-origin'
    );

    assert.equal(
        h.requests[1].options.headers['X-CSRF-TOKEN'],
        'test-csrf-token'
    );

    assert.equal(
        h.elements['mission-progress-status'].textContent,
        'Η αποστολή ολοκληρώθηκε!'
    );

    assert.equal(
        h.elements['mission-duration'].textContent,
        'Χρόνος ολοκλήρωσης: 00:02:05'
    );

    assert.equal(
        h.elements['mission-completion-message'].textContent,
        'Η αποστολή ολοκληρώθηκε επιτυχώς!'
    );

    assert.equal(
        h.elements['mission-complete-button'].disabled,
        true
    );
});

test('handles rejected completion and refreshes missing requirements', async () => {
    const updatedMission = missionView({
        missingRequirements: ['FINAL_OBJECTIVE']
    });

    const h = createHarness([
        {
            status: 200,
            body: missionView({
                missingRequirements: []
            })
        },
        {
            status: 409,
            body: {
                outcome: 'NOT_COMPLETED',
                mission: updatedMission
            }
        },
        {
            status: 200,
            body: updatedMission
        }
    ]);

    await h.settle();

    await h.completeMission();

    assert.equal(
        h.elements['mission-completion-message'].textContent,
        'Δεν έχουν ικανοποιηθεί ακόμη όλες οι προϋποθέσεις.'
    );

    assert.equal(
        h.elements['mission-progress-summary'].textContent,
        '1/2 βασικές προϋποθέσεις ολοκλήρωσης'
    );

    assert.equal(
        h.elements['mission-complete-button'].disabled,
        true
    );
});

test('displays an access error when mission status cannot be loaded', async () => {
    const h = createHarness([
        {
            status: 403,
            body: {
                error: 'Forbidden'
            }
        }
    ]);

    await h.settle();

    assert.equal(
        h.elements['mission-progress-status'].textContent,
        'Δεν έχεις δικαίωμα πρόσβασης σε αυτή την αποστολή.'
    );
});
