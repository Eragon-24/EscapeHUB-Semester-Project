
(() => {
    'use strict';

    const card = document.getElementById('mission-progress-card');

    if (!card) {
        return;
    }

    const sessionId = card.dataset.sessionId;

    if (!sessionId) {
        return;
    }

    const elements = {
        status: document.getElementById('mission-progress-status'),
        summary: document.getElementById('mission-progress-summary'),
        progressBar: document.getElementById('mission-progress-bar'),
        requirements: document.getElementById('mission-requirements-list'),
        startedAt: document.getElementById('mission-started-at'),
        completedAt: document.getElementById('mission-completed-at'),
        duration: document.getElementById('mission-duration'),
        completeButton: document.getElementById('mission-complete-button'),
        message: document.getElementById('mission-completion-message')
    };

    const missionUrl =
        `/game-sessions/${encodeURIComponent(sessionId)}/mission`;

    const completionUrl =
        `${missionUrl}/complete`;

    const requirements = [
        {
            key: 'EXIT_UNLOCKED',
            label: 'Ξεκλείδωμα εξόδου'
        },
        {
            key: 'FINAL_OBJECTIVE',
            label: 'Ολοκλήρωση τελικού στόχου'
        }
    ];

    const csrfToken =
        document.querySelector('meta[name="_csrf"]')?.content;

    const csrfHeader =
        document.querySelector('meta[name="_csrf_header"]')?.content;

    let loading = false;
    let submitting = false;
    let intervalId = null;

    function formatDate(value) {
        if (!value) {
            return 'Δεν έχει καταγραφεί';
        }

        const date = new Date(value);

        if (Number.isNaN(date.getTime())) {
            return 'Μη διαθέσιμη ημερομηνία';
        }

        return new Intl.DateTimeFormat('el-GR', {
            dateStyle: 'short',
            timeStyle: 'short'
        }).format(date);
    }

    function formatDuration(seconds) {
        const totalSeconds = Math.max(0, Math.floor(seconds));

        const hours = Math.floor(totalSeconds / 3600);
        const minutes = Math.floor((totalSeconds % 3600) / 60);
        const remainingSeconds = totalSeconds % 60;

        return [hours, minutes, remainingSeconds]
            .map(value => String(value).padStart(2, '0'))
            .join(':');
    }

    function renderMission(mission) {
        if (!mission || typeof mission !== 'object') {
            throw new Error('Μη έγκυρη απάντηση από τον διακομιστή.');
        }

        const completed = mission.status === 'COMPLETED';

        const missing = new Set(
            Array.isArray(mission.missingRequirements)
                ? mission.missingRequirements
                : []
        );

        const completedCount = completed
            ? requirements.length
            : requirements.filter(
                requirement => !missing.has(requirement.key)
            ).length;

        elements.status.textContent = completed
            ? 'Η αποστολή ολοκληρώθηκε!'
            : 'Η αποστολή βρίσκεται σε εξέλιξη.';

        elements.summary.textContent =
            `${completedCount}/${requirements.length} βασικές προϋποθέσεις ολοκλήρωσης`;

        elements.progressBar.max = requirements.length;
        elements.progressBar.value = completedCount;

        elements.requirements.replaceChildren();

        requirements.forEach(requirement => {
            const isCompleted =
                completed || !missing.has(requirement.key);

            const item = document.createElement('li');

            item.textContent =
                `${isCompleted ? '✓' : '○'} ${requirement.label}`;

            elements.requirements.appendChild(item);
        });

        elements.startedAt.textContent =
            `Έναρξη αποστολής: ${formatDate(mission.startedAt)}`;

        elements.completedAt.textContent =
            `Ολοκλήρωση αποστολής: ${
                completed
                    ? formatDate(mission.completedAt)
                    : 'Δεν έχει ολοκληρωθεί ακόμη'
            }`;

        elements.duration.textContent =
            mission.durationSeconds !== null &&
            mission.durationSeconds !== undefined
                ? `Χρόνος ολοκλήρωσης: ${formatDuration(mission.durationSeconds)}`
                : 'Χρόνος ολοκλήρωσης: Διαθέσιμος μετά την ολοκλήρωση';

        elements.completeButton.disabled =
            submitting || completed || missing.size > 0;
    }

    function handleHttpError(status) {
        switch (status) {
            case 401:
                return 'Απαιτείται σύνδεση χρήστη.';

            case 403:
                return 'Δεν έχεις δικαίωμα πρόσβασης σε αυτή την αποστολή.';

            case 404:
                return 'Η συνεδρία δεν βρέθηκε.';

            case 409:
                return 'Η συνεδρία δεν είναι πλέον ενεργή.';

            default:
                return `Παρουσιάστηκε σφάλμα επικοινωνίας (${status}).`;
        }
    }

    async function loadMission() {
        if (loading || submitting) {
            return;
        }

        loading = true;

        try {
            const response = await fetch(missionUrl, {
                method: 'GET',
                credentials: 'same-origin',
                headers: {
                    'Accept': 'application/json'
                }
            });

            if (!response.ok) {
                elements.status.textContent =
                    handleHttpError(response.status);
                return;
            }

            const mission = await response.json();

            renderMission(mission);
        } catch (error) {
            console.error('Mission progress error:', error);

            elements.status.textContent =
                'Δεν ήταν δυνατή η φόρτωση της προόδου αποστολής.';
        } finally {
            loading = false;
        }
    }

    async function completeMission() {
        if (submitting || elements.completeButton.disabled) {
            return;
        }

        submitting = true;
        elements.completeButton.disabled = true;

        elements.message.textContent =
            'Γίνεται προσπάθεια ολοκλήρωσης της αποστολής...';

        const headers = {
            'Accept': 'application/json'
        };

        if (csrfToken && csrfHeader) {
            headers[csrfHeader] = csrfToken;
        }

        try {
            const response = await fetch(completionUrl, {
                method: 'POST',
                credentials: 'same-origin',
                headers
            });

            const result = await response.json().catch(() => null);

            if (result?.mission) {
                renderMission(result.mission);
            }

            if (response.ok) {
                elements.message.textContent =
                    'Η αποστολή ολοκληρώθηκε επιτυχώς!';
            } else if (response.status === 409) {
                if (result?.mission?.status === 'COMPLETED') {
                    elements.message.textContent =
                        'Η αποστολή είναι ήδη ολοκληρωμένη.';
                } else {
                    elements.message.textContent =
                        result?.error ||
                        'Δεν έχουν ικανοποιηθεί ακόμη όλες οι προϋποθέσεις.';
                }
            } else {
                elements.message.textContent =
                    result?.error ||
                    handleHttpError(response.status);
            }
        } catch (error) {
            console.error('Mission completion error:', error);

            elements.message.textContent =
                'Δεν ήταν δυνατή η επικοινωνία με τον διακομιστή.';
        } finally {
            submitting = false;
            await loadMission();
        }
    }

    elements.completeButton.addEventListener('click', completeMission);

    window.addEventListener('escapehub:progress', loadMission);

    loadMission();

    intervalId = window.setInterval(loadMission, 4000);

    window.addEventListener('pagehide', () => {
        if (intervalId !== null) {
            window.clearInterval(intervalId);
        }
    });
})();
