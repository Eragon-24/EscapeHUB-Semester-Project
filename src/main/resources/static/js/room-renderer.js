(function (root) {
    'use strict';

    function sortByDepth(items) {
        if (!Array.isArray(items)) {
            throw new TypeError('Depth items must be an array.');
        }

        var ordered = items.map(function (item, index) {
            if (!item || !Number.isFinite(item.depth)) {
                throw new TypeError(
                    'Depth-sorted item at index ' + index + ' must define a finite depth.'
                );
            }

            if (typeof item.draw !== 'function') {
                throw new TypeError(
                    'Depth-sorted item at index ' + index + ' must define a draw function.'
                );
            }

            return {
                item: item,
                depth: item.depth,
                index: index
            };
        });

        ordered.sort(function (left, right) {
            if (left.depth !== right.depth) {
                return left.depth - right.depth;
            }
            return left.index - right.index;
        });

        return ordered.map(function (entry) {
            return entry.item;
        });
    }

    function drawLayer(layers, name, context) {
        if (typeof layers[name] === 'function') {
            layers[name](context);
        }
    }

    function renderFrame(context, layers) {
        if (!context) {
            throw new TypeError('A rendering context is required.');
        }

        layers = layers || {};

        // 1. Room environment.
        drawLayer(layers, 'drawBackground', context);

        // 2. Floor and floor decorations.
        drawLayer(layers, 'drawFloor', context);

        // 3. Objects that always remain behind actors.
        drawLayer(layers, 'drawBack', context);

        // 4. Objects and actors are drawn from back to front.
        var items = typeof layers.getDepthItems === 'function'
            ? layers.getDepthItems(context)
            : layers.depthItems;

        var orderedItems = sortByDepth(items || []);

        orderedItems.forEach(function (item) {
            item.draw(context, item);
        });

        // 5. Elements that overlap actors.
        drawLayer(layers, 'drawForeground', context);

        // 6. Lighting and atmospheric effects.
        drawLayer(layers, 'drawEffects', context);

        // 7. Interaction indicators and debug information.
        drawLayer(layers, 'drawOverlay', context);

        return orderedItems;
    }

    root.EscapeHubRoomRenderer = {
        sortByDepth: sortByDepth,
        renderFrame: renderFrame
    };
})(typeof window !== 'undefined' ? window : globalThis);
