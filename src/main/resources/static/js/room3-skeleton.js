/*
 * Room 3 (data hall) - skeleton renderer.
 *
 * Draws simple placeholders (rectangles + labels) on a canvas using the same palette as
 * multiplayer-room.js. render(ctx) draws the whole room (used by room3-preview.html); the layer
 * functions can also be called one by one when the room is integrated into the game canvas. It contains no puzzle logic, no locks and no
 * room transition.
 *
 * For the member in charge of layering / sprites:
 *   EscapeHubRoom3.setPainter('chem-shelf', function (ctx, item) {
 *       ctx.drawImage(shelfImage, item.x, item.y, item.w, item.h);
 *       return true;   // true = the placeholder is NOT drawn
 *   });
 * A painter works for any id in room3-layout.js (furniture, floor decoration and doors).
 *
 * Debug overlay: open the page with ?room3Debug=1 to see zones, obstacles, trigger zones,
 * entry points and anchors.
 */
(function () {
    'use strict';

    var layout = window.EscapeHubRoom3Layout;
    if (!layout) {
        return;
    }

    // Same palette as multiplayer-room.js (floor #30393e, walls #5d6f7d, wood #695038, ...).
    var STYLES = {
        wood: { fill: '#695038', stroke: '#9b774f', text: '#eedebe' },
        metal: { fill: '#3b4a52', stroke: '#7b8f98', text: '#dfe7ea' },
        glass: { fill: '#2b4a4c', stroke: '#7fb8b0', text: '#dcefec' },
        console: { fill: '#26343d', stroke: '#57919c', text: '#d6e8ec' },
        crate: { fill: '#5b4a33', stroke: '#8d7650', text: '#eadfc6' },
        board: { fill: '#1f2a2c', stroke: '#8a9a94', text: '#dce1dc' }
    };

    var DOOR_STYLE = { fill: '#584136', stroke: '#b1956a', arrow: '#e0be62', text: '#ebe6d6' };
    var SLOT_STYLE = { fill: '#161d26', stroke: '#e2ba5d', text: '#e2ba5d' };
    var HINT_STYLE = { fill: '#161d26', stroke: '#57919c', text: '#9fd0d9' };

    var painters = {};
    var debugEnabled = false;
    try {
        debugEnabled = new URLSearchParams(window.location.search).get('room3Debug') === '1';
    } catch (e) {
        debugEnabled = false;
    }

    function customPaint(ctx, item) {
        var painter = painters[item.id];
        return typeof painter === 'function' && painter(ctx, item) === true;
    }

    function wrapLabel(ctx, text, maxWidth) {
        if (ctx.measureText(text).width <= maxWidth) {
            return [text];
        }
        var words = text.split(' ');
        if (words.length < 2) {
            return [text];
        }
        var middle = Math.ceil(words.length / 2);
        return [words.slice(0, middle).join(' '), words.slice(middle).join(' ')];
    }

    function drawCenteredLabel(ctx, item, color) {
        ctx.save();
        ctx.fillStyle = color;
        ctx.font = (item.h < 30 || item.w < 30 ? '11px' : 'bold 12px') + ' sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        if (item.w < 30 && item.h > item.w * 2) {
            // Narrow wall-mounted items: vertical label.
            ctx.translate(item.x + item.w / 2, item.y + item.h / 2);
            ctx.rotate(-Math.PI / 2);
            ctx.fillText(item.label, 0, 0);
            ctx.restore();
            return;
        }
        var lines = wrapLabel(ctx, item.label, item.w - 10);
        var lineHeight = 14;
        var startY = item.y + item.h / 2 - ((lines.length - 1) * lineHeight) / 2;
        lines.forEach(function (line, index) {
            ctx.fillText(line, item.x + item.w / 2, startY + index * lineHeight);
        });
        ctx.restore();
    }

    function drawFurnitureItem(ctx, item) {
        if (customPaint(ctx, item)) {
            return;
        }
        var style = STYLES[item.style] || STYLES.metal;
        ctx.fillStyle = style.fill;
        ctx.fillRect(item.x, item.y, item.w, item.h);
        ctx.strokeStyle = style.stroke;
        ctx.lineWidth = 3;
        ctx.strokeRect(item.x, item.y, item.w, item.h);
        drawCenteredLabel(ctx, item, style.text);
    }

    function drawFurniture(ctx, wallMounted) {
        layout.furniture.forEach(function (item) {
            var isWall = item.layer === 'wall';
            if (isWall !== wallMounted) {
                return;
            }
            drawFurnitureItem(ctx, item);
        });
    }

    // --- layer: floorDecor ---------------------------------------------------------------

    function drawFloorLayer(ctx) {

        var environmentArt = window.EscapeHubRoom3EnvironmentArt;
        if (environmentArt && typeof environmentArt.drawFloor === 'function') {
            environmentArt.drawFloor(ctx);
        }

        layout.floorDecor.forEach(function (item) {
            if (customPaint(ctx, item)) {
                return;
            }
            ctx.save();
            if (item.kind === 'mat') {
                ctx.fillStyle = 'rgba(87, 145, 156, 0.14)';
                ctx.fillRect(item.x, item.y, item.w, item.h);
                ctx.strokeStyle = 'rgba(87, 145, 156, 0.45)';
                ctx.lineWidth = 2;
                ctx.strokeRect(item.x, item.y, item.w, item.h);
            } else if (item.kind === 'hazard') {
                ctx.strokeStyle = 'rgba(224, 190, 98, 0.55)';
                ctx.lineWidth = 3;
                ctx.setLineDash([14, 10]);
                ctx.strokeRect(item.x, item.y, item.w, item.h);
            }
            ctx.restore();
        });
    }

    // --- layer: furniture ----------------------------------------------------------------

    function drawFurnitureLayer(ctx) {
        drawFurniture(ctx, false);
    }

    // --- layer: wall (wall-mounted items + doors) ----------------------------------------

    function drawArrow(ctx, door) {
        var cx = door.rect.x + door.rect.w / 2;
        var cy = door.rect.y + door.rect.h / 2;
        var dir = door.side === 'left' ? -1 : 1;
        ctx.fillStyle = DOOR_STYLE.arrow;
        ctx.beginPath();
        ctx.moveTo(cx + dir * 7, cy);
        ctx.lineTo(cx - dir * 5, cy - 9);
        ctx.lineTo(cx - dir * 5, cy + 9);
        ctx.closePath();
        ctx.fill();
    }

    function drawDoorLabel(ctx, door) {
        ctx.save();
        ctx.fillStyle = DOOR_STYLE.text;
        ctx.font = 'bold 12px sans-serif';
        ctx.textBaseline = 'middle';
        var y = door.rect.y + door.rect.h + 18;
        if (door.side === 'left') {
            ctx.textAlign = 'left';
            ctx.fillText(door.label, 93, y);
        } else {
            ctx.textAlign = 'right';
            ctx.fillText(door.label, 867, y);
        }
        ctx.restore();
    }

    function drawDoorLayer(ctx) {
        drawFurniture(ctx, true);
        layout.doors.forEach(function (door) {
            if (!customPaint(ctx, door)) {
                ctx.fillStyle = DOOR_STYLE.fill;
                ctx.fillRect(door.rect.x, door.rect.y, door.rect.w, door.rect.h);
                ctx.strokeStyle = DOOR_STYLE.stroke;
                ctx.lineWidth = 3;
                ctx.strokeRect(door.rect.x, door.rect.y, door.rect.w, door.rect.h);
                drawArrow(ctx, door);
            }
            drawDoorLabel(ctx, door);
        });
    }

    // --- layer: markers (puzzle slots / hints) -------------------------------------------

    function drawMarker(ctx, anchor, glyph, style) {
        ctx.save();
        ctx.fillStyle = style.fill;
        ctx.strokeStyle = style.stroke;
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.arc(anchor.x, anchor.y, 9, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = style.text;
        ctx.font = 'bold 12px sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(glyph, anchor.x, anchor.y + 1);
        ctx.restore();
    }

    function drawMarkerLayer(ctx) {
        layout.hintSpots.forEach(function (spot) {
            drawMarker(ctx, spot.anchor, 'i', HINT_STYLE);
        });
        layout.puzzleSlots.forEach(function (slot) {
            drawMarker(ctx, slot.anchor, '?', SLOT_STYLE);
        });
    }

    // --- layer: overlay (debug) ----------------------------------------------------------

    function strokeRect(ctx, rect, color, dash) {
        ctx.save();
        ctx.strokeStyle = color;
        ctx.lineWidth = 1.5;
        ctx.setLineDash(dash || []);
        ctx.strokeRect(rect.x, rect.y, rect.w, rect.h);
        ctx.restore();
    }

    function tag(ctx, text, x, y, color) {
        ctx.save();
        ctx.fillStyle = color;
        ctx.font = '10px monospace';
        ctx.textAlign = 'left';
        ctx.textBaseline = 'alphabetic';
        ctx.fillText(text, x, y);
        ctx.restore();
    }

    function cross(ctx, point, color) {
        ctx.save();
        ctx.strokeStyle = color;
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(point.x - 7, point.y);
        ctx.lineTo(point.x + 7, point.y);
        ctx.moveTo(point.x, point.y - 7);
        ctx.lineTo(point.x, point.y + 7);
        ctx.stroke();
        ctx.restore();
    }

    function drawOverlayLayer(ctx) {
        if (!debugEnabled) {
            return;
        }
        layout.zones.forEach(function (zone) {
            strokeRect(ctx, zone.rect, 'rgba(160, 190, 255, 0.55)', [6, 5]);
            tag(ctx, zone.id, zone.rect.x + 4, zone.rect.y + zone.rect.h - 5, '#a0beff');
        });
        layout.furniture.forEach(function (item) {
            if (item.collidable) {
                strokeRect(ctx, item, '#ff6b6b');
            }
            tag(ctx, item.id, item.x + 3, item.y - 4, '#ffb3b3');
        });
        layout.doors.forEach(function (door) {
            strokeRect(ctx, door.triggerZone, '#6bff95', [4, 4]);
            tag(ctx, door.id + ' trigger', door.triggerZone.x, door.triggerZone.y - 4, '#9bffb8');
            cross(ctx, door.entry, '#6bff95');
        });
        layout.puzzleSlots.forEach(function (slot) {
            tag(ctx, slot.id, slot.anchor.x + 12, slot.anchor.y + 4, '#e2ba5d');
        });
        layout.hintSpots.forEach(function (spot) {
            tag(ctx, spot.id, spot.anchor.x + 12, spot.anchor.y + 4, '#9fd0d9');
        });
        cross(ctx, layout.spawn, '#ffffff');
        tag(ctx, 'spawn', layout.spawn.x + 10, layout.spawn.y + 4, '#ffffff');
    }

    // --- data for other members ----------------------------------------------------------

    // Room 3 has no collision rules yet: every item is visual-only (see room3-layout.js).
    function getObstacles() {
        return layout.furniture
            .filter(function (item) {
                return item.collidable === true;
            })
            .map(function (item) {
                var rect = item.collisionRect || item;

                return {
                    id: item.id,
                    minX: rect.x,
                    minY: rect.y,
                    maxX: rect.x + rect.w,
                    maxY: rect.y + rect.h
                };
            });
    }

    // --- base room + full render (used by room3-preview.html) ---------------------------

    function drawBaseLayer(ctx) {

        var environmentArt = window.EscapeHubRoom3EnvironmentArt;
        if (environmentArt && typeof environmentArt.drawBackground === 'function') {
            environmentArt.drawBackground(ctx);
            return;
        }

        ctx.fillStyle = '#0c1017';
        ctx.fillRect(0, 0, 960, 640);

        ctx.fillStyle = '#161d26';
        ctx.beginPath();
        ctx.roundRect(35, 58, 890, 540, 18);
        ctx.fill();
        ctx.strokeStyle = '#5d6f7d';
        ctx.lineWidth = 5;
        ctx.stroke();

        var b = layout.bounds;
        ctx.fillStyle = '#30393e';
        ctx.fillRect(b.left, b.top, b.right - b.left, b.bottom - b.top);
        ctx.strokeStyle = 'rgba(255, 255, 255, 0.04)';
        ctx.lineWidth = 1;
        for (var x = b.left + 45; x < b.right; x += 45) {
            ctx.beginPath();
            ctx.moveTo(x, b.top);
            ctx.lineTo(x, b.bottom);
            ctx.stroke();
        }
        for (var y = b.top + 45; y < b.bottom; y += 45) {
            ctx.beginPath();
            ctx.moveTo(b.left, y);
            ctx.lineTo(b.right, y);
            ctx.stroke();
        }
    }

    function drawTitle(ctx) {
        ctx.save();
        ctx.strokeStyle = '#69777c';
        ctx.lineWidth = 3;
        ctx.strokeRect(layout.bounds.left, layout.bounds.top,
            layout.bounds.right - layout.bounds.left, layout.bounds.bottom - layout.bounds.top);
        ctx.fillStyle = '#dce1dc';
        ctx.font = 'bold 17px sans-serif';
        ctx.fillText(layout.title, 95, 125);
        ctx.restore();
    }

    function drawSpawn(ctx) {
        ctx.save();
        ctx.fillStyle = '#e0be62';
        ctx.strokeStyle = '#161d26';
        ctx.lineWidth = 3;
        ctx.beginPath();
        ctx.arc(layout.spawn.x, layout.spawn.y, 18, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
        ctx.restore();
    }

    function render(ctx, options) {
        options = options || {};

        drawBaseLayer(ctx);
        drawFloorLayer(ctx);
        drawTitle(ctx);
        drawFurnitureLayer(ctx);
        drawDoorLayer(ctx);
        drawMarkerLayer(ctx);

        if (typeof options.drawActors === 'function') {
            options.drawActors(ctx);
        }

        if (options.showSpawn !== false) {
            drawSpawn(ctx);
        }

        drawOverlayLayer(ctx);
    }

    function getExitPoints() {
        return layout.doors.map(function (door) {
            return {
                id: door.id,
                side: door.side,
                label: door.label,
                targetRoomId: door.targetRoomId,
                triggerZone: door.triggerZone,
                entry: door.entry
            };
        });
    }

    window.EscapeHubRoom3 = {
        layers: layout.layers,
        getSpawn: function () {
            return { x: layout.spawn.x, y: layout.spawn.y };
        },
        getObstacles: getObstacles,
        getExitPoints: getExitPoints,
        setPainter: function (id, painter) {
            painters[id] = painter;
        },
        drawBaseLayer: drawBaseLayer,
        render: render,
        drawFloorLayer: drawFloorLayer,
        drawFurnitureLayer: drawFurnitureLayer,
        drawDoorLayer: drawDoorLayer,
        drawMarkerLayer: drawMarkerLayer,
        drawOverlayLayer: drawOverlayLayer
    };
})();