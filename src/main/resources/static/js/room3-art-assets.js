/*
 * Room 3 pixel-art assets.
 * Load after room3-skeleton.js and before room3-preview.js.
 * Visual-only: this file does not change layout, movement, collision or puzzle logic.
 */
(function (root) {
    'use strict';

    var room = root.EscapeHubRoom3;
    if (!room || typeof room.setPainter !== 'function') {
        console.warn('[Room 3 art] EscapeHubRoom3 is not available. Check script order.');
        return;
    }

    var base = '/assets/room3/';
    var definitions = {
        'server-rack-1': { file: 'server-rack-1.png', rect: function (i) {
            return { x: i.x - 4, y: i.y - 5, w: i.w + 8, h: i.h + 12 };
        } },
        'server-rack-2': { file: 'server-rack-2.png', rect: function (i) {
            return { x: i.x - 4, y: i.y - 5, w: i.w + 8, h: i.h + 12 };
        } },
        'filing-cabinets': { file: 'filing-cabinets.png', rect: function (i) {
            return { x: i.x - 5, y: i.y - 4, w: i.w + 10, h: i.h + 12 };
        } },
        'archive-shelves': {
            file: 'archive-shelves.png',
            rect: function (i) {
                return {
                    x: i.x,
                    y: i.y - 10,
                    w: i.w,
                    h: 100
                };
            }
        },
        'analysis-table': {
            file: 'analysis-table.png',
            rect: function (i) {
                return {
                    x: i.x,
                    y: i.y,
                    w: i.w,
                    h: i.h
                };
            }
        },
        'data-safe': { file: 'data-safe.png', rect: function (i) {
            return { x: i.x - 2, y: i.y - 8, w: i.w + 4, h: 100 };
        } },
        'terminal-desk': { file: 'terminal-desk.png', rect: function (i) {
            return { x: i.x - 8, y: i.y - 17, w: i.w + 16, h: 112 };
        } },
        'generator': { file: 'generator.png', rect: function (i) {
            return { x: i.x - 8, y: i.y - 12, w: i.w + 16, h: 104 };
        } },
        'reading-desk': { file: 'reading-desk.png', rect: function (i) {
            return { x: i.x - 8, y: i.y - 31, w: i.w + 16, h: 123 };
        } },
        'wall-map': { file: 'wall-map.png', rect: function (i) {
            return { x: i.x, y: i.y - 30, w: i.w, h: 108 };
        } },
        'entry-mat': { file: 'entry-mat.png', rect: function (i) {
            return { x: i.x - 7, y: i.y - 5, w: i.w + 14, h: i.h + 10 };
        } }
    };

    var images = {};
    var canvas = document.getElementById('room3-canvas');

    function redraw() {
        if (!canvas || !canvas.getContext) {
            return;
        }

        if (typeof root.EscapeHubRoom3PreviewRender === 'function') {
            root.EscapeHubRoom3PreviewRender();
        } else if (room.render) {
            room.render(canvas.getContext('2d'));
        }
    }

    Object.keys(definitions).forEach(function (id) {
        var image = new Image();
        images[id] = image;
        image.onload = redraw;
        image.onerror = function () {
            console.warn('[Room 3 art] Could not load ' + definitions[id].file);
        };
        image.src = base + definitions[id].file;

        room.setPainter(id, function (ctx, item) {
            if (!image.complete || !image.naturalWidth) {
                return false;
            }
            var rect = definitions[id].rect(item);
            var scale = Math.min(rect.w / image.naturalWidth, rect.h / image.naturalHeight);
            var drawW = Math.round(image.naturalWidth * scale);
            var drawH = Math.round(image.naturalHeight * scale);
            var x = Math.round(rect.x + (rect.w - drawW) / 2);
            var y = Math.round(rect.y + (rect.h - drawH) / 2);
            ctx.save();
            ctx.imageSmoothingEnabled = false;
            if (id === 'reading-desk') {
                ctx.fillStyle = 'rgba(0, 0, 0, 0.25)';
                ctx.beginPath();
                ctx.ellipse(
                    rect.x + rect.w / 2,
                    rect.y + rect.h - 1,
                    rect.w * 0.42,
                    Math.max(3, rect.h * 0.045),
                    0, 0, Math.PI * 2
                );
                ctx.fill();
            }
            ctx.drawImage(image, x, y, drawW, drawH);
            ctx.restore();
            return true;
        });
    });

    room.setPainter('wall-map', function (ctx, item) {
        var image = images['wall-map'];

        if (!image.complete || !image.naturalWidth) {
            return false;
        }

        var r = definitions['wall-map'].rect(item);

        ctx.save();

        // Shadow behind the board.
        ctx.fillStyle = 'rgba(0, 0, 0, 0.38)';
        ctx.fillRect(r.x + 4, r.y + 5, r.w, r.h);

        // Industrial wall mounting rail.
        ctx.fillStyle = '#26343a';
        ctx.fillRect(r.x + 8, r.y - 8, r.w - 16, 7);

        ctx.strokeStyle = '#82949a';
        ctx.lineWidth = 2;
        ctx.strokeRect(r.x + 8, r.y - 8, r.w - 16, 7);

        // Two mounting brackets.
        [r.x + 12, r.x + r.w - 24].forEach(function (x) {
            ctx.fillStyle = '#53646b';
            ctx.fillRect(x, r.y - 8, 12, 17);

            ctx.fillStyle = '#a0a9a2';
            ctx.fillRect(x + 4, r.y - 5, 3, 3);

            ctx.fillStyle = '#172128';
            ctx.fillRect(x + 4, r.y + 2, 3, 3);
        });

        // Draw the actual wall map.
        var scale = Math.min(r.w / image.naturalWidth, r.h / image.naturalHeight);
        var w = image.naturalWidth * scale;
        var h = image.naturalHeight * scale;

        ctx.imageSmoothingEnabled = false;
        ctx.drawImage(
            image,
            r.x + (r.w - w) / 2,
            r.y + (r.h - h) / 2,
            w,
            h
        );

        ctx.restore();
        return true;
    });


    room.setPainter('projector-screen', function (ctx, item) {
        var x = item.x;
        var y = item.y - 5;
        var w = item.w;
        var h = item.h + 10;

        ctx.save();

        // Shadow.
        ctx.fillStyle = 'rgba(0, 0, 0, 0.4)';
        ctx.fillRect(x + 3, y + 4, w, h);

        // Outer metal frame.
        ctx.fillStyle = '#172229';
        ctx.fillRect(x, y, w, h);

        ctx.strokeStyle = '#87999c';
        ctx.lineWidth = 3;
        ctx.strokeRect(x + 1, y + 1, w - 2, h - 2);

        // Inner bevel.
        ctx.fillStyle = '#34464b';
        ctx.fillRect(x + 5, y + 5, w - 10, h - 10);

        // Display glass.
        ctx.fillStyle = '#10282c';
        ctx.fillRect(x + 9, y + 8, w - 18, h - 16);

        ctx.strokeStyle = 'rgba(87, 190, 185, 0.65)';
        ctx.lineWidth = 1;
        ctx.strokeRect(x + 9, y + 8, w - 18, h - 16);

        // Data waveform.
        ctx.strokeStyle = '#64b7a5';
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(x + 22, y + h / 2);

        for (var i = 0; i < 13; i++) {
            ctx.lineTo(
                x + 24 + i * 18,
                y + h / 2 + Math.sin(i * 1.7) * 5
            );
        }

        ctx.stroke();

        // Small data activity bars.
        ctx.fillStyle = '#579b98';
        for (var b = 0; b < 12; b++) {
            var bh = 2 + (b % 4) * 2;
            ctx.fillRect(x + 20 + b * 10, y + h - 10 - bh, 5, bh);
        }

        // Amber warning indicator.
        ctx.fillStyle = '#c99b4c';
        ctx.fillRect(x + w - 19, y + 9, 5, 4);

        // Metal screws.
        ctx.fillStyle = '#a9b5b0';
        [
            [x + 4, y + 4],
            [x + w - 7, y + 4],
            [x + 4, y + h - 7],
            [x + w - 7, y + h - 7]
        ].forEach(function (p) {
            ctx.fillRect(p[0], p[1], 3, 3);
        });

        ctx.restore();
        return true;
    });

    // Entrance mat uses its detailed sprite.
    // Analysis frame is hidden because the analysis desk has its own visual footprint.
    room.setPainter('analysis-frame', function () {
        return true;
    });

    // Entry mat is handled like every other sprite painter.
    root.EscapeHubRoom3Art = {
        assetCount: Object.keys(definitions).length,
        loadedCount: function () {
            return Object.keys(images).filter(function (id) {
                return images[id].complete && images[id].naturalWidth > 0;
            }).length;
        }
    };
}(window));
