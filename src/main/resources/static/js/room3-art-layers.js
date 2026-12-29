
/*
 * Room 3 - Data Hall environment artwork.
 * Follows the Room 1 environment-layer architecture.
 * Background and floor are rendered once and reused.
 * Does not modify layout, movement, collision or gameplay.
 */
(function (root) {
    'use strict';

    var WIDTH = 960;
    var HEIGHT = 640;

    var BOUNDS = {
        left: 75,
        top: 95,
        right: 885,
        bottom: 570
    };

    function randomGenerator(seed) {
        var value = seed;
        return function () {
            value = (value * 1664525 + 1013904223) >>> 0;
            return value / 4294967296;
        };
    }

    function createLayer(painter) {
        var canvas = document.createElement('canvas');
        canvas.width = WIDTH;
        canvas.height = HEIGHT;

        painter(canvas.getContext('2d'));
        return canvas;
    }

    function roundedRect(ctx, x, y, w, h, radius) {
        ctx.beginPath();
        ctx.roundRect(x, y, w, h, radius);
    }

    function drawRivet(ctx, x, y) {
        ctx.fillStyle = '#111a20';
        ctx.fillRect(x - 2, y - 2, 5, 5);
        ctx.fillStyle = 'rgba(177, 191, 190, 0.48)';
        ctx.fillRect(x - 1, y - 1, 2, 2);
    }

    function paintBackground(ctx) {
        ctx.fillStyle = '#0a1016';
        ctx.fillRect(0, 0, WIDTH, HEIGHT);

        var darkness = ctx.createRadialGradient(
            480, 310, 100, 480, 310, 650
        );
        darkness.addColorStop(0, '#18232b');
        darkness.addColorStop(1, '#080d13');

        ctx.fillStyle = darkness;
        ctx.fillRect(0, 0, WIDTH, HEIGHT);

        // Outer industrial wall.
        var wallGradient = ctx.createLinearGradient(0, 58, 0, 598);
        wallGradient.addColorStop(0, '#35434a');
        wallGradient.addColorStop(0.5, '#26333a');
        wallGradient.addColorStop(1, '#19252c');

        roundedRect(ctx, 35, 58, 890, 540, 18);
        ctx.fillStyle = wallGradient;
        ctx.fill();

        ctx.strokeStyle = '#71828a';
        ctx.lineWidth = 5;
        ctx.stroke();

        roundedRect(ctx, 43, 66, 874, 524, 12);
        ctx.strokeStyle = 'rgba(8, 14, 19, 0.9)';
        ctx.lineWidth = 3;
        ctx.stroke();

        // Upper wall metal panels.
        for (var x = 85; x < 880; x += 100) {
            var panel = ctx.createLinearGradient(x, 65, x, 94);
            panel.addColorStop(0, '#46555c');
            panel.addColorStop(1, '#29363d');

            ctx.fillStyle = panel;
            ctx.fillRect(x, 67, 88, 27);

            ctx.strokeStyle = 'rgba(140, 160, 165, 0.24)';
            ctx.lineWidth = 1;
            ctx.strokeRect(x, 67, 88, 27);

            drawRivet(ctx, x + 7, 74);
            drawRivet(ctx, x + 81, 74);
        }

        // Side and lower wall panels.
        for (var y = 110; y < 570; y += 92) {
            ctx.fillStyle = '#202d34';
            ctx.fillRect(47, y, 27, 78);
            ctx.fillRect(886, y, 27, 78);

            ctx.strokeStyle = 'rgba(130, 155, 163, 0.2)';
            ctx.strokeRect(47, y, 27, 78);
            ctx.strokeRect(886, y, 27, 78);

            drawRivet(ctx, 60, y + 10);
            drawRivet(ctx, 899, y + 10);
        }

        // Industrial conduit along the upper wall.
        ctx.strokeStyle = '#121d23';
        ctx.lineWidth = 9;
        ctx.beginPath();
        ctx.moveTo(105, 84);
        ctx.lineTo(410, 84);
        ctx.lineTo(430, 72);
        ctx.lineTo(550, 72);
        ctx.lineTo(570, 84);
        ctx.lineTo(850, 84);
        ctx.stroke();

        ctx.strokeStyle = '#64747a';
        ctx.lineWidth = 2;
        ctx.stroke();

        // Small warning light.
        ctx.fillStyle = '#351e1c';
        ctx.fillRect(840, 68, 24, 13);

        ctx.fillStyle = '#9b493c';
        ctx.fillRect(848, 70, 8, 8);

        // Subtle wall lighting.
        ctx.fillStyle = 'rgba(87, 145, 156, 0.18)';
        ctx.fillRect(82, 105, 3, 110);
        ctx.fillRect(875, 280, 3, 100);

        ctx.fillStyle = 'rgba(226, 186, 93, 0.55)';
        ctx.fillRect(120, 88, 36, 2);
        ctx.fillRect(805, 88, 36, 2);
    }

    function paintFloor(ctx) {
        var random = randomGenerator(381205);

        var width = BOUNDS.right - BOUNDS.left;
        var height = BOUNDS.bottom - BOUNDS.top;

        ctx.fillStyle = '#30393e';
        ctx.fillRect(BOUNDS.left, BOUNDS.top, width, height);

        ctx.save();
        ctx.beginPath();
        ctx.rect(BOUNDS.left, BOUNDS.top, width, height);
        ctx.clip();

        // Subtle variations between floor tiles.
        for (var y = BOUNDS.top; y < BOUNDS.bottom; y += 45) {
            for (var x = BOUNDS.left; x < BOUNDS.right; x += 45) {
                ctx.fillStyle = random() > 0.5
                    ? 'rgba(125, 140, 137, 0.035)'
                    : 'rgba(5, 12, 16, 0.065)';

                ctx.fillRect(x, y, 45, 45);
            }
        }

        // Tile grout.
        ctx.strokeStyle = 'rgba(9, 17, 21, 0.34)';
        ctx.lineWidth = 1;

        for (var gx = BOUNDS.left + 45; gx < BOUNDS.right; gx += 45) {
            ctx.beginPath();
            ctx.moveTo(gx, BOUNDS.top);
            ctx.lineTo(gx, BOUNDS.bottom);
            ctx.stroke();
        }

        for (var gy = BOUNDS.top + 45; gy < BOUNDS.bottom; gy += 45) {
            ctx.beginPath();
            ctx.moveTo(BOUNDS.left, gy);
            ctx.lineTo(BOUNDS.right, gy);
            ctx.stroke();
        }

        // Surface imperfections.
        for (var i = 0; i < 230; i++) {
            var sx = BOUNDS.left + random() * width;
            var sy = BOUNDS.top + random() * height;
            var size = 1 + random() * 3;

            ctx.fillStyle = random() > 0.5
                ? 'rgba(5, 12, 15, 0.2)'
                : 'rgba(155, 164, 151, 0.09)';

            ctx.fillRect(sx, sy, size, size);
        }

        // Old floor stains.
        for (var s = 0; s < 8; s++) {
            var stainX = 105 + random() * 750;
            var stainY = 130 + random() * 410;
            var radius = 12 + random() * 25;

            var stain = ctx.createRadialGradient(
                stainX, stainY, 2,
                stainX, stainY, radius
            );

            stain.addColorStop(0, 'rgba(13, 24, 27, 0.27)');
            stain.addColorStop(1, 'rgba(13, 24, 27, 0)');

            ctx.fillStyle = stain;
            ctx.beginPath();
            ctx.arc(stainX, stainY, radius, 0, Math.PI * 2);
            ctx.fill();
        }

        // Faint cyan illumination near the server area.
        var serverGlow = ctx.createRadialGradient(
            165, 220, 4, 165, 220, 150
        );
        serverGlow.addColorStop(0, 'rgba(65, 155, 160, 0.12)');
        serverGlow.addColorStop(1, 'rgba(65, 155, 160, 0)');

        ctx.fillStyle = serverGlow;
        ctx.fillRect(75, 110, 250, 230);

        // Faint illumination near the terminal.
        var terminalGlow = ctx.createRadialGradient(
            800, 360, 4, 800, 360, 130
        );
        terminalGlow.addColorStop(0, 'rgba(65, 155, 160, 0.09)');
        terminalGlow.addColorStop(1, 'rgba(65, 155, 160, 0)');

        ctx.fillStyle = terminalGlow;
        ctx.fillRect(680, 260, 205, 230);

        // Darkened corners.
        var floorShade = ctx.createRadialGradient(
            480, 320, 90, 480, 320, 490
        );
        floorShade.addColorStop(0, 'rgba(0, 0, 0, 0)');
        floorShade.addColorStop(1, 'rgba(0, 0, 0, 0.34)');

        ctx.fillStyle = floorShade;
        ctx.fillRect(BOUNDS.left, BOUNDS.top, width, height);

        ctx.restore();

        // Worn metal boundary.
        ctx.strokeStyle = '#69777c';
        ctx.lineWidth = 3;
        ctx.strokeRect(
            BOUNDS.left, BOUNDS.top, width, height
        );

        ctx.strokeStyle = 'rgba(10, 17, 21, 0.8)';
        ctx.lineWidth = 1;
        ctx.strokeRect(
            BOUNDS.left + 4, BOUNDS.top + 4,
            width - 8, height - 8
        );
    }

    // Render static artwork once.
    var backgroundLayer = createLayer(paintBackground);
    var floorLayer = createLayer(paintFloor);

    root.EscapeHubRoom3EnvironmentArt = {
        drawBackground: function (ctx) {
            ctx.drawImage(backgroundLayer, 0, 0);
        },
        drawFloor: function (ctx) {
            ctx.drawImage(floorLayer, 0, 0);
        }
    };

})(window);
