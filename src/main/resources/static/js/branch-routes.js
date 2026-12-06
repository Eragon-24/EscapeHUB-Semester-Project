/*
 * US-036: branch routes of the active mission run. The server decides what is locked, available or discovered;
 * this script only shows it and reloads it whenever the shared state of the session changes.
 */
(function () {
    'use strict';

    var card = document.getElementById('routes-card');
    if (!card) {
        return;
    }

    var base = '/game-sessions/' + encodeURIComponent(card.getAttribute('data-session-id')) + '/routes';
    var list = document.getElementById('routes-list');
    var objective = document.getElementById('objective-status');
    var message = document.getElementById('route-message');
    var request = 0;

    function metaContent(name) {
        var meta = document.querySelector('meta[name="' + name + '"]');
        return meta ? meta.getAttribute('content') : null;
    }

    function element(tag, text) {
        var node = document.createElement(tag);
        node.textContent = text;
        return node;
    }

    function discoveryItem(routeId, discovery) {
        var item = element('li', discovery.title + (discovery.state === 'LOCKED' ? ' (κλειδωμένο)' : ''));
        if (discovery.state === 'AVAILABLE') {
            var button = element('button', 'Εξερεύνηση');
            button.type = 'button';
            button.addEventListener('click', function () {
                explore(routeId, discovery.id);
            });
            item.appendChild(document.createTextNode(' '));
            item.appendChild(button);
        } else if (discovery.text) {
            item.appendChild(element('p', discovery.text));
        }
        return item;
    }

    function render(view) {
        list.textContent = '';
        view.routes.forEach(function (route) {
            list.appendChild(element('h3', route.title));
            var items = document.createElement('ul');
            route.discoveries.forEach(function (discovery) {
                items.appendChild(discoveryItem(route.id, discovery));
            });
            list.appendChild(items);
        });
        objective.textContent = view.objectiveCompleted
            ? 'Τελικός στόχος: ολοκληρώθηκε! Μάθατε τι συνέβη στο εργαστήριο.'
            : 'Τελικός στόχος: ' + view.objectiveFound + ' από ' + view.objectiveRequired + ' στοιχεία.';
    }

    function load() {
        var current = ++request;
        fetch(base, {headers: {'Accept': 'application/json'}, credentials: 'same-origin'})
            .then(function (response) {
                if (!response.ok) {
                    throw new Error('HTTP ' + response.status);
                }
                return response.json();
            })
            .then(function (view) {
                if (current === request) {
                    render(view);
                }
            })
            .catch(function () {
                objective.textContent = 'Οι διαδρομές δεν είναι διαθέσιμες αυτή τη στιγμή.';
            });
    }

    function explore(routeId, discoveryId) {
        var headers = {'Accept': 'application/json'};
        var token = metaContent('_csrf');
        var header = metaContent('_csrf_header');
        if (token && header) {
            headers[header] = token;
        }
        fetch(base + '/' + encodeURIComponent(routeId) + '/discoveries/' + encodeURIComponent(discoveryId), {
            method: 'POST', headers: headers, credentials: 'same-origin'
        }).then(function (response) {
            return response.json();
        }).then(function (body) {
            message.textContent = body.message || body.error || '';
            load();
        }).catch(function () {
            message.textContent = 'Η εξερεύνηση απέτυχε. Δοκιμάστε ξανά.';
        });
    }

    window.addEventListener('escapehub:progress', load);
    load();
})();
