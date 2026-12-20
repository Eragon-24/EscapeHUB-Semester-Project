/*
 * Room 3 preview: draws the Room 3 skeleton on its own canvas. No movement, no puzzles,
 * no transitions. Open /room3-preview.html (login required) or /room3-preview.html?room3Debug=1.
 */
(function () {
    'use strict';

    var canvas = document.getElementById('room3-canvas');
    if (!canvas || !window.EscapeHubRoom3) {
        return;
    }
    window.EscapeHubRoom3.render(canvas.getContext('2d'));
}());
