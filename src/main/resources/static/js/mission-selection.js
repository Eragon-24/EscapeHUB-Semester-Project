(() => {
    'use strict';

    const card = document.getElementById('mission-selection-card');
    if (!card || !card.dataset.sessionId) {
        return;
    }

    const url = `/game-sessions/${encodeURIComponent(card.dataset.sessionId)}/mission-selection`;
    const status = document.getElementById('mission-selection-status');
    const list = document.getElementById('mission-selection-list');
    const message = document.getElementById('mission-selection-message');
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

    let busy = false;
    let knownRunId;
    let firstLoad = true;

    function describe(view) {
        const chosen = view.missions.find((mission) => mission.selected);
        if (!chosen) {
            return view.canSelect
                ? 'Επιλέξτε αποστολή για την ομάδα σας.'
                : 'Ο δημιουργός της συνεδρίας δεν έχει επιλέξει αποστολή ακόμη.';
        }
        if (view.completed) {
            return `Η αποστολή «${chosen.name}» ολοκληρώθηκε.`;
        }
        return `Τρέχουσα αποστολή: «${chosen.name}»`
            + (view.inProgress ? ' (σε εξέλιξη, μπορείτε να τη συνεχίσετε).' : '.');
    }

    function render(view) {
        status.textContent = describe(view);
        list.replaceChildren();
        view.missions.forEach((mission) => {
            const item = document.createElement('li');
            const label = document.createElement('span');
            label.textContent = mission.selected ? `${mission.name} ✔` : mission.name;
            item.appendChild(label);
            if (view.canSelect && !mission.selected) {
                const button = document.createElement('button');
                button.type = 'button';
                button.textContent = 'Επιλογή';
                button.addEventListener('click', () => choose(mission.id));
                item.appendChild(document.createTextNode(' '));
                item.appendChild(button);
            }
            list.appendChild(item);
        });
    }

    async function load() {
        if (busy) {
            return;
        }
        try {
            const response = await fetch(url, {
                headers: {Accept: 'application/json'}, credentials: 'same-origin'
            });
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            const view = await response.json();
            if (!firstLoad && view.runId !== knownRunId) {
                // Another player changed the mission: the room, puzzles and routes belong to the new run.
                window.location.reload();
                return;
            }
            firstLoad = false;
            knownRunId = view.runId;
            render(view);
        } catch (error) {
            status.textContent = 'Δεν ήταν δυνατή η φόρτωση των αποστολών.';
        }
    }

    async function choose(missionId) {
        busy = true;
        message.textContent = '';
        const headers = {Accept: 'application/json', 'Content-Type': 'application/x-www-form-urlencoded'};
        if (csrfToken && csrfHeader) {
            headers[csrfHeader] = csrfToken;
        }
        try {
            const response = await fetch(url, {
                method: 'POST', headers, credentials: 'same-origin',
                body: new URLSearchParams({missionId})
            });
            const body = await response.json();
            if (!response.ok) {
                message.textContent = body.error || 'Η επιλογή δεν ήταν δυνατή.';
                return;
            }
            // The room, puzzles and routes belong to the chosen mission, so the page is loaded again.
            window.location.reload();
        } catch (error) {
            message.textContent = 'Η επιλογή δεν ήταν δυνατή.';
        } finally {
            busy = false;
        }
    }

    load();
    // The other members see the creator's choice without reloading by hand.
    window.setInterval(load, 5000);
})();
