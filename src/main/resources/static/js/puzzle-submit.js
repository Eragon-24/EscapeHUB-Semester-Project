/* Sends puzzle answers and ordered actions to the server. The server owns puzzle progress. */
(function () {
    'use strict';

    var card = document.getElementById('puzzle-card');
    var container = document.getElementById('puzzle-list');
    if (!card || !container) {
        return;
    }

    var sessionId = card.getAttribute('data-session-id');
    var csrfToken = metaContent('_csrf');
    var csrfHeader = metaContent('_csrf_header');
    var forms = {};

    window.EscapeHubFocusPuzzle = function (puzzleId) {
        var parts = forms[puzzleId];
        if (!parts) {
            return false;
        }

        var input = parts.form.querySelector('input[name="answer"]');
        if (!input) {
            return false;
        }

        input.scrollIntoView({behavior: 'smooth', block: 'center'});
        input.focus();
        return true;
    };
    function metaContent(name) {
        var meta = document.querySelector('meta[name="' + name + '"]');
        return meta ? meta.getAttribute('content') : null;
    }

    function base() {
        return '/game-sessions/' + encodeURIComponent(sessionId) + '/puzzles';
    }

    function post(path, body) {
        var headers = {'Content-Type': 'application/x-www-form-urlencoded'};
        if (csrfToken && csrfHeader) {
            headers[csrfHeader] = csrfToken;
        }
        return fetch(path, {method: 'POST', headers: headers, body: body});
    }

    function readResult(response) {
        return response.json().then(function (body) {
            if (!response.ok) {
                throw new Error(body.error || 'Η ενέργεια δεν έγινε δεκτή.');
            }
            return body;
        });
    }

    function markSolved(puzzleId) {
        var parts = forms[puzzleId];
        if (!parts) {
            return;
        }
        parts.controls.forEach(function (control) {
            control.disabled = true;
        });
        parts.form.classList.add('puzzle-solved');
    }

    function submitAnswer(puzzle, answer, feedback) {
        post(base() + '/' + encodeURIComponent(puzzle.id) + '/answer',
            'answer=' + encodeURIComponent(answer))
            .then(readResult)
            .then(function (result) {
                feedback.textContent = result.message;
                if (result.status === 'ACCEPTED' || result.status === 'ALREADY_SOLVED') {
                    markSolved(puzzle.id);
                }
            }).catch(function (error) {
                feedback.textContent = error.message;
            });
    }

    function submitAction(puzzle, actionId, feedback) {
        post(base() + '/' + encodeURIComponent(puzzle.id) + '/actions/' + encodeURIComponent(actionId), '')
            .then(readResult)
            .then(function (result) {
                feedback.textContent = result.message + ' (' + result.completedActions + '/' + result.totalActions + ')';
                if (result.status === 'COMPLETED' || result.status === 'ALREADY_SOLVED') {
                    markSolved(puzzle.id);
                }
            }).catch(function (error) {
                feedback.textContent = error.message;
            });
    }

    function render(puzzle) {
        var form = document.createElement('form');
        var prompt = document.createElement('p');
        var feedback = document.createElement('p');
        var controls = [];

        prompt.textContent = puzzle.prompt;
        feedback.className = 'muted-message';
        feedback.setAttribute('role', 'status');
        form.appendChild(prompt);

        if (puzzle.actionSequence) {
            puzzle.actions.forEach(function (actionId) {
                var button = document.createElement('button');
                button.type = 'button';
                button.textContent = actionId.replace(/-/g, ' ');
                button.addEventListener('click', function () {
                    submitAction(puzzle, actionId, feedback);
                });
                controls.push(button);
                form.appendChild(button);
            });
        } else {
            var input = document.createElement('input');
            var button = document.createElement('button');
            input.type = 'text';
            input.name = 'answer';
            input.required = true;
            input.setAttribute('aria-label', 'Απάντηση για ' + puzzle.id);
            button.type = 'submit';
            button.textContent = 'Υποβολή απάντησης';
            controls.push(input, button);
            form.appendChild(input);
            form.appendChild(button);
            form.addEventListener('submit', function (event) {
                event.preventDefault();
                submitAnswer(puzzle, input.value, feedback);
            });
        }

        form.appendChild(feedback);
        container.appendChild(form);
        forms[puzzle.id] = {form: form, controls: controls};
    }

    fetch(base(), {headers: {'Accept': 'application/json'}})
        .then(function (response) {
            return response.ok ? response.json() : [];
        })
        .then(function (puzzles) {
            puzzles.forEach(render);
            applyProgress();
        });

    function applyProgress() {
        if (!window.EscapeHubSharedState) {
            return;
        }
        window.EscapeHubSharedState.current().completedPuzzleIds.forEach(markSolved);
    }

    window.addEventListener('escapehub:progress', applyProgress);
})();
