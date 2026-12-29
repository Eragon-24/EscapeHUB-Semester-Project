/*
 * Room 1 (hub / spawn) - skeleton renderer.
 *
 * Draws Room 1 furniture, puzzle markers and shared door lock states on the existing canvas of
 * multiplayer-room.js using the same palette. Puzzle solving stays in the puzzle submission flow.
 *
 * For the member in charge of layering / sprites:
 *   EscapeHubRoom1.setPainter('chem-shelf', function (ctx, item) {
 *       ctx.drawImage(shelfImage, item.x, item.y, item.w, item.h);
 *       return true;   // true = the placeholder is NOT drawn
 *   });
 * A painter works for any id in room1-layout.js (including legacy furniture and the top door).
 *
 * Debug overlay: open the page with ?room1Debug=1 to see zones, obstacles, trigger zones,
 * entry points and anchors.
 */
(function () {
    'use strict';

    var layout = window.EscapeHubRoom1Layout;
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
    var unlockedDoors = Object.create(null);
    var debugEnabled = false;
    try {
        debugEnabled = new URLSearchParams(window.location.search).get('room1Debug') === '1';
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
            if (item.legacy || isWall !== wallMounted) {
                return;
            }
            drawFurnitureItem(ctx, item);
        });
    }

    // --- layer: floorDecor ---------------------------------------------------------------

    function drawFloorLayer(ctx) {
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

    function drawDoorLabel(ctx, door, unlocked) {
        ctx.save();
        ctx.fillStyle = unlocked ? '#8fe0bc' : DOOR_STYLE.text;
        ctx.font = 'bold 12px sans-serif';
        ctx.textBaseline = 'middle';
        var y = door.rect.y + door.rect.h + 16;
        if (door.side === 'left') {
            ctx.textAlign = 'left';
            ctx.fillText(door.label, 93, y);
            ctx.font = '10px sans-serif';
            ctx.fillText(unlocked ? 'ΑΝΟΙΧΤΗ' : 'ΚΛΕΙΔΩΜΕΝΗ', 93, y + 13);
        } else {
            ctx.textAlign = 'right';
            ctx.fillText(door.label, 867, y);
            ctx.font = '10px sans-serif';
            ctx.fillText(unlocked ? 'ΑΝΟΙΧΤΗ' : 'ΚΛΕΙΔΩΜΕΝΗ', 867, y + 13);
        }
        ctx.restore();
    }

    function drawDoorLayer(ctx) {
        drawFurniture(ctx, true);
        layout.doors.forEach(function (door) {
            // The top door is drawn by multiplayer-room.js through the same painter hook.
            if (door.legacy) {
                return;
            }
            var unlocked = unlockedDoors[door.id] === true;
            if (!customPaint(ctx, door)) {
                ctx.fillStyle = unlocked ? '#0d2826' : DOOR_STYLE.fill;
                ctx.fillRect(door.rect.x, door.rect.y, door.rect.w, door.rect.h);
                ctx.strokeStyle = unlocked ? '#75d9ad' : DOOR_STYLE.stroke;
                ctx.lineWidth = 3;
                ctx.strokeRect(door.rect.x, door.rect.y, door.rect.w, door.rect.h);
                if (unlocked) {
                    ctx.strokeStyle = '#b7f2d5';
                    ctx.lineWidth = 2;
                    ctx.beginPath();
                    ctx.moveTo(door.rect.x + 5, door.rect.y + door.rect.h - 7);
                    ctx.lineTo(door.rect.x + door.rect.w - 8, door.rect.y + 8);
                    ctx.stroke();
                } else {
                    drawArrow(ctx, door);
                }
            }
            drawDoorLabel(ctx, door, unlocked);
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
            if (door.legacy) {
                strokeRect(ctx, door.rect, '#ff6b6b');
            }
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

    function getObstacles() {
        var doorObstacles = layout.doors
            .filter(function (door) {
                return door.legacy;
            })
            .map(function (door) {
                return door.rect;
            });
        return layout.furniture
            .filter(function (item) {
                return item.collidable;
            })
            .concat(doorObstacles)
            .map(function (item) {
                return { minX: item.x, minY: item.y, maxX: item.x + item.w, maxY: item.y + item.h };
            });
    }

    function drawLegacyObject(ctx, id, defaultPainter) {
        var item = layout.furniture.concat(layout.doors).find(function (entry) {
            return entry.id === id && entry.legacy;
        });
        if (!item) {
            return false;
        }
        if (!customPaint(ctx, item) && typeof defaultPainter === 'function') {
            defaultPainter();
        }
        return true;
    }

    // --- data for the shared depth renderer ---------------------------------------------

    function getDepthItems(legacyPainters) {
        var groups = Object.create(null);
        var groupOrder = [];

        layout.furniture.forEach(function (item) {
            if (item.layer === 'wall' || item.layer === 'foreground') return;
            var groupId = item.depthGroup || item.id;
            var group = groups[groupId];
            if (!group) {
                group = { id: groupId, depth: item.y + item.h, items: [] };
                groups[groupId] = group;
                groupOrder.push(group);
            }
            group.depth = Math.max(group.depth, item.y + item.h);
            group.items.push(item);
        });

        return groupOrder.map(function (group) {
            return {
                id: group.id,
                depth: group.depth,
                draw: function (ctx) {
                    group.items.forEach(function (item) {
                        var painter = legacyPainters && legacyPainters[item.id];
                        if (item.legacy && typeof painter === 'function') painter(ctx, item);
                        else drawFurnitureItem(ctx, item);
                    });
                }
            };
        });
    }

    function drawForegroundLayer(ctx) {
        layout.furniture.forEach(function (item) {
            if (item.layer === 'foreground') {
                drawFurnitureItem(ctx, item);
            }
        });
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

    window.EscapeHubRoom1 = {
        layers: layout.layers,
        getSpawn: function () {
            return { x: layout.spawn.x, y: layout.spawn.y };
        },
        getObstacles: getObstacles,
        getExitPoints: getExitPoints,
        setDoorUnlocked: function (id, unlocked) {
            unlockedDoors[id] = unlocked === true;
        },
        getDepthItems: getDepthItems,
        drawForegroundLayer: drawForegroundLayer,
        drawLegacyObject: drawLegacyObject,
        setPainter: function (id, painter) {
            painters[id] = painter;
        },
        drawFloorLayer: drawFloorLayer,
        drawFurnitureLayer: drawFurnitureLayer,
        drawDoorLayer: drawDoorLayer,
        drawMarkerLayer: drawMarkerLayer,
        drawOverlayLayer: drawOverlayLayer
    };
})();
