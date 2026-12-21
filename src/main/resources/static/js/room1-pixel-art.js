/* Room 1 pixel-art sprite registry — Part 2.
 * Loads transparent PNG sprites and replaces vector placeholder painters.
 * Keep layout IDs and interaction bounds unchanged.
 */
(function (root) {
    'use strict';

    var room = root.EscapeHubRoom1;
    if (!room) {
        console.error('Room 1 pixel art: EscapeHubRoom1 is unavailable.');
        return;
    }

    var spriteIds = [
        'lab-bench', 'chest', 'chem-shelf', 'fume-hood', 'power-console',
        'lab-table', 'old-computer', 'crates', 'wall-terminal',
        'blackboard', 'wall-poster'
    ];
    var sprites = Object.create(null);
    var loaded = 0;
    var failed = [];

    function drawSprite(ctx, item, image) {
        ctx.save();
        var previousSmoothing = ctx.imageSmoothingEnabled;
        ctx.imageSmoothingEnabled = false;
        ctx.drawImage(image, item.x, item.y, item.w, item.h);
        ctx.imageSmoothingEnabled = previousSmoothing;
        ctx.restore();
    }

    spriteIds.forEach(function (id) {
        var image = new Image();
        sprites[id] = image;
        image.onload = function () {
            loaded += 1;
            if (loaded + failed.length === spriteIds.length) {
                root.dispatchEvent(new Event('room1ArtAssetsLoaded'));
            }
        };
        image.onerror = function () {
            failed.push(id);
            console.error('Room 1 pixel-art asset failed to load:', id);
            if (loaded + failed.length === spriteIds.length) {
                root.dispatchEvent(new Event('room1ArtAssetsLoaded'));
            }
        };
        image.src = '/assets/room1/' + id + '.png';

        room.setPainter(id, function (ctx, item) {
            if (!image.complete || image.naturalWidth === 0) return false;
            drawSprite(ctx, item, image);
            return true;
        });
    });

    // The notebook artwork is already integrated into the bench sprite.
    // Its independent interaction coordinates remain unchanged.
    room.setPainter('notebook', function () { return true; });

    root.EscapeHubRoom1PixelArt = {
        sprites: sprites,
        getStatus: function () {
            return {
                loaded: loaded,
                failed: failed.slice(),
                total: spriteIds.length
            };
        }
    };
})(window);
