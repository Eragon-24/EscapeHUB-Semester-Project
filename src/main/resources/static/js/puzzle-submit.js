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
    var loadedPuzzles = {};
    var historicalItems = [
        {id: 'eniac', title: 'ENIAC', year: 1946, search: 'ENIAC 1946 computer'},
        {id: 'telescope', title: 'Τηλεσκόπιο Hans Lippershey', year: 1608, search: 'Hans Lippershey telescope'},
        {id: 'difference-engine', title: 'Difference Engine του Babbage', year: 1822, search: 'Babbage Difference Engine 1822'},
        {id: 'newcomen-engine', title: 'Ατμομηχανή Newcomen', year: 1712, search: 'Newcomen atmospheric engine 1712'}
    ];

    window.EscapeHubFocusPuzzle = function (puzzleId) {
        var parts = forms[puzzleId];
        if (!parts) {
            return false;
        }

        var target = parts.form.querySelector('input[name="answer"]') || parts.controls[0];
        if (!target) {
            return false;
        }

        target.scrollIntoView({behavior: 'smooth', block: 'center'});
        target.focus();
        return true;
    };
    window.EscapeHubSubmitPuzzleAction = function (puzzleId, actionId) {
        var puzzle = loadedPuzzles[puzzleId];
        var parts = forms[puzzleId];
        if (!puzzle || !parts) return false;
        parts.form.scrollIntoView({behavior: 'smooth', block: 'center'});
        submitAction(puzzle, actionId, parts.feedback);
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

        if (puzzle.id === 'historical-images') {
            renderHistoricalImages(puzzle, form, feedback, controls);
        } else if (puzzle.id === 'element-sequence') {
            renderWikidataReferences(form);
            renderAnswerInput(puzzle, form, feedback, controls);
        } else if (puzzle.id === 'triad-keys') {
            var teamwork = document.createElement('p');
            teamwork.textContent = 'Πηγαίνετε στους τρεις σταθμούς. Κάθε παίκτης ενεργοποιεί έναν σταθμό με Shift+E.';
            form.appendChild(teamwork);
        } else if (puzzle.actionSequence) {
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
        forms[puzzle.id] = {form: form, controls: controls, feedback: feedback};
        loadedPuzzles[puzzle.id] = puzzle;
    }

    function renderWikidataReferences(form) {
        var resources = [
            ['Carbon', 'Q623'], ['Hydrogen', 'Q556'],
            ['Nitrogen', 'Q627'], ['Oxygen', 'Q629']
        ];
        var links = document.createElement('ul');
        resources.forEach(function (resource) {
            var item = document.createElement('li');
            var link = document.createElement('a');
            link.href = 'https://www.wikidata.org/wiki/' + resource[1];
            link.target = '_blank';
            link.rel = 'noopener noreferrer';
            link.textContent = resource[0] + ' — Wikidata';
            item.appendChild(link);
            links.appendChild(item);
        });
        form.appendChild(links);
    }

    function renderAnswerInput(puzzle, form, feedback, controls) {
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

    function renderHistoricalImages(puzzle, form, feedback, controls) {
        var cardList = document.createElement('div');
        var submitButton = document.createElement('button');
        var order = historicalItems.slice();
        cardList.className = 'historical-image-list';
        submitButton.type = 'button';
        submitButton.textContent = 'Υποβολή χρονολογικής σειράς';

        function drawCards() {
            cardList.textContent = '';
            order.forEach(function (item, index) {
                var card = document.createElement('article');
                var image = document.createElement('img');
                var title = document.createElement('h3');
                var year = document.createElement('p');
                var earlier = document.createElement('button');
                var later = document.createElement('button');
                card.className = 'historical-image-card';
                image.alt = item.title;
                image.loading = 'lazy';
                image.src = '/images/room1-image-placeholder.svg';
                title.textContent = item.title;
                year.textContent = String(item.year);
                earlier.type = 'button';
                earlier.textContent = '↑ Παλαιότερη θέση';
                earlier.disabled = index === 0;
                later.type = 'button';
                later.textContent = '↓ Νεότερη θέση';
                later.disabled = index === order.length - 1;
                earlier.addEventListener('click', function () { move(index, -1); });
                later.addEventListener('click', function () { move(index, 1); });
                card.appendChild(image);
                card.appendChild(title);
                card.appendChild(year);
                card.appendChild(earlier);
                card.appendChild(later);
                cardList.appendChild(card);
                controls.push(earlier, later);
                loadWikimediaImage(item, image);
            });
        }

        function move(index, delta) {
            var destination = index + delta;
            if (destination < 0 || destination >= order.length) return;
            var item = order[index];
            order[index] = order[destination];
            order[destination] = item;
            drawCards();
        }

        submitButton.addEventListener('click', function () {
            var code = order.map(function (item) { return String(item.year).slice(-1); }).join('');
            submitAnswer(puzzle, code, feedback);
        });
        controls.push(submitButton);
        form.appendChild(cardList);
        form.appendChild(submitButton);
        drawCards();
    }

    function loadWikimediaImage(item, image) {
        var endpoint = 'https://commons.wikimedia.org/w/api.php?action=query'
            + '&generator=search&gsrnamespace=6&gsrlimit=1&prop=imageinfo&iiprop=url'
            + '&iiurlwidth=320&format=json&origin=*&gsrsearch='
            + encodeURIComponent(item.search);
        fetch(endpoint, {headers: {'Accept': 'application/json'}})
            .then(function (response) {
                if (!response.ok) throw new Error('Wikimedia unavailable');
                return response.json();
            })
            .then(function (result) {
                var pages = result.query && result.query.pages;
                var page = pages && Object.keys(pages).map(function (key) { return pages[key]; })[0];
                var imageInfo = page && page.imageinfo && page.imageinfo[0];
                var source = imageInfo && (imageInfo.thumburl || imageInfo.url);
                if (!source) throw new Error('Image not found');
                image.src = source;
            })
            .catch(function () {
                image.alt = item.title + ' — η εικόνα Wikimedia δεν φορτώθηκε';
                image.removeAttribute('src');
                image.classList.add('historical-image-missing');
            });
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
