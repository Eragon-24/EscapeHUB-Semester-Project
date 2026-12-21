/* Room 1 pixel-art floor texture.
 * Overrides only the floor artwork; layout, object positions and collisions are untouched.
 */
(function (root) {
    'use strict';

    var art = root.EscapeHubRoom1Art;
    if (!art || typeof art.drawFloor !== 'function') {
        console.error('Room 1 floor art: EscapeHubRoom1Art is unavailable.');
        return;
    }

    var fallbackDrawFloor = art.drawFloor;
    var texture = new Image();
    var loaded = false;
    var failed = false;

    texture.onload = function () {
        loaded = true;
        root.dispatchEvent(new Event('room1ArtAssetsLoaded'));
    };

    texture.onerror = function () {
        failed = true;
        console.error('Room 1 floor texture failed to load.');
        root.dispatchEvent(new Event('room1ArtAssetsLoaded'));
    };

    texture.src = '/assets/room1/floor-tile.png';

    art.drawFloor = function (ctx) {
        if (!loaded || failed) {
            fallbackDrawFloor(ctx);
            return;
        }

        ctx.save();
        ctx.beginPath();
        ctx.rect(75, 95, 810, 475);
        ctx.clip();

        var pattern = ctx.createPattern(texture, 'repeat');
        if (pattern) {
            ctx.imageSmoothingEnabled = false;
            ctx.fillStyle = pattern;
            ctx.fillRect(75, 95, 810, 475);
        } else {
            fallbackDrawFloor(ctx);
        }

        // Keep the walkable area slightly subdued so sprites and interaction markers stand out.
        ctx.fillStyle = 'rgba(5, 11, 15, 0.13)';
        ctx.fillRect(75, 95, 810, 475);
        ctx.restore();
    };

    root.EscapeHubRoom1FloorArt = {
        getStatus: function () {
            return {
                loaded: loaded,
                failed: failed,
                width: loaded ? texture.naturalWidth : 0,
                height: loaded ? texture.naturalHeight : 0
            };
        }
    };
})(window);
