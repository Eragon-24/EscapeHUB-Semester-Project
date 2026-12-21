
(function (root) {
    'use strict';

    var WIDTH = 960;
    var HEIGHT = 640;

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

        var ctx = canvas.getContext('2d');
        painter(ctx);

        return canvas;
    }

    function roundedRect(ctx, x, y, w, h, radius) {
        ctx.beginPath();
        ctx.moveTo(x + radius, y);
        ctx.lineTo(x + w - radius, y);
        ctx.quadraticCurveTo(x + w, y, x + w, y + radius);
        ctx.lineTo(x + w, y + h - radius);
        ctx.quadraticCurveTo(x + w, y + h, x + w - radius, y + h);
        ctx.lineTo(x + radius, y + h);
        ctx.quadraticCurveTo(x, y + h, x, y + h - radius);
        ctx.lineTo(x, y + radius);
        ctx.quadraticCurveTo(x, y, x + radius, y);
        ctx.closePath();
    }

    function drawRivet(ctx, x, y) {
        ctx.fillStyle = '#172128';
        ctx.beginPath();
        ctx.arc(x, y, 3, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = 'rgba(170, 190, 195, 0.35)';
        ctx.beginPath();
        ctx.arc(x - 1, y - 1, 1, 0, Math.PI * 2);
        ctx.fill();
    }

    function paintBackground(ctx) {
        ctx.fillStyle = '#0a1016';
        ctx.fillRect(0, 0, WIDTH, HEIGHT);

        var darkness = ctx.createRadialGradient(
            480, 300, 100,
            480, 300, 620
        );
        darkness.addColorStop(0, '#18232b');
        darkness.addColorStop(1, '#080d13');

        ctx.fillStyle = darkness;
        ctx.fillRect(0, 0, WIDTH, HEIGHT);

        // Outer industrial wall structure.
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

        ctx.strokeStyle = 'rgba(8, 14, 19, 0.9)';
        ctx.lineWidth = 3;
        roundedRect(ctx, 43, 66, 874, 524, 12);
        ctx.stroke();

        // Upper wall metal panels.
        for (var x = 85; x < 880; x += 100) {
            var panelGradient = ctx.createLinearGradient(x, 65, x, 94);
            panelGradient.addColorStop(0, '#46555c');
            panelGradient.addColorStop(1, '#29363d');

            ctx.fillStyle = panelGradient;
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
        ctx.lineTo(530, 72);
        ctx.lineTo(550, 84);
        ctx.lineTo(850, 84);
        ctx.stroke();

        ctx.strokeStyle = '#64747a';
        ctx.lineWidth = 2;
        ctx.stroke();

        // Small warning light.
        ctx.fillStyle = '#351e1c';
        ctx.fillRect(840, 68, 24, 13);

        ctx.fillStyle = '#9b493c';
        ctx.beginPath();
        ctx.arc(852, 74, 4, 0, Math.PI * 2);
        ctx.fill();

        // Facility identification plate.
        ctx.fillStyle = '#172229';
        ctx.fillRect(350, 65, 260, 25);
        ctx.strokeStyle = '#687980';
        ctx.lineWidth = 1;
        ctx.strokeRect(350, 65, 260, 25);

        ctx.fillStyle = '#a4b0ae';
        ctx.font = 'bold 10px sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText('BIO RESEARCH FACILITY  /  SECTOR 01', 480, 77);

        // Darkened corners and worn wall areas.
        var cornerShade = ctx.createRadialGradient(
            480, 320, 220,
            480, 320, 610
        );
        cornerShade.addColorStop(0, 'rgba(0, 0, 0, 0)');
        cornerShade.addColorStop(1, 'rgba(0, 0, 0, 0.48)');

        ctx.fillStyle = cornerShade;
        ctx.fillRect(0, 0, WIDTH, HEIGHT);
    }

    function paintFloor(ctx) {
        var random = randomGenerator(481205);

        // Concrete base.
        ctx.fillStyle = '#30393e';
        ctx.fillRect(75, 95, 810, 475);

        ctx.save();
        ctx.beginPath();
        ctx.rect(75, 95, 810, 475);
        ctx.clip();

        // Subtle variations between concrete slabs.
        for (var y = 95; y < 570; y += 48) {
            for (var x = 75; x < 885; x += 48) {
                ctx.fillStyle = random() > 0.5
                    ? 'rgba(125, 140, 137, 0.025)'
                    : 'rgba(5, 12, 16, 0.055)';

                ctx.fillRect(x, y, 48, 48);
            }
        }

        // Fine grout lines.
        ctx.strokeStyle = 'rgba(9, 17, 21, 0.28)';
        ctx.lineWidth = 1;

        for (var gx = 95; gx < 885; gx += 48) {
            ctx.beginPath();
            ctx.moveTo(gx, 95);
            ctx.lineTo(gx, 570);
            ctx.stroke();
        }

        for (var gy = 143; gy < 570; gy += 48) {
            ctx.beginPath();
            ctx.moveTo(75, gy);
            ctx.lineTo(885, gy);
            ctx.stroke();
        }

        // Concrete stains and tiny surface imperfections.
        for (var i = 0; i < 260; i++) {
            var sx = 78 + random() * 804;
            var sy = 98 + random() * 469;
            var size = 1 + random() * 3;

            ctx.fillStyle = random() > 0.5
                ? 'rgba(5, 12, 15, 0.19)'
                : 'rgba(155, 164, 151, 0.09)';

            ctx.fillRect(sx, sy, size, size);
        }

        // Faded liquid stains.
        for (var s = 0; s < 9; s++) {
            var stainX = 105 + random() * 750;
            var stainY = 130 + random() * 410;
            var stainRadius = 12 + random() * 25;

            var stain = ctx.createRadialGradient(
                stainX, stainY, 2,
                stainX, stainY, stainRadius
            );

            stain.addColorStop(0, 'rgba(13, 24, 27, 0.27)');
            stain.addColorStop(1, 'rgba(13, 24, 27, 0)');

            ctx.fillStyle = stain;
            ctx.beginPath();
            ctx.arc(stainX, stainY, stainRadius, 0, Math.PI * 2);
            ctx.fill();
        }

        // Short scratches in the concrete.
        for (var c = 0; c < 34; c++) {
            var cx = 90 + random() * 780;
            var cy = 110 + random() * 445;
            var length = 5 + random() * 19;

            ctx.strokeStyle = 'rgba(8, 15, 18, 0.34)';
            ctx.lineWidth = 1;
            ctx.beginPath();
            ctx.moveTo(cx, cy);
            ctx.lineTo(cx + length, cy - 1 - random() * 3);
            ctx.stroke();
        }

        // Floor lighting: brighter near the center, darker at the edges.
        var floorShade = ctx.createRadialGradient(
            480, 320, 90,
            480, 320, 490
        );
        floorShade.addColorStop(0, 'rgba(0, 0, 0, 0)');
        floorShade.addColorStop(1, 'rgba(0, 0, 0, 0.34)');

        ctx.fillStyle = floorShade;
        ctx.fillRect(75, 95, 810, 475);

        ctx.restore();

        // Worn metal boundary around the floor.
        ctx.strokeStyle = '#69777c';
        ctx.lineWidth = 3;
        ctx.strokeRect(75, 95, 810, 475);

        ctx.strokeStyle = 'rgba(10, 17, 21, 0.8)';
        ctx.lineWidth = 1;
        ctx.strokeRect(79, 99, 802, 467);
    }

    // Render static artwork once. Reuse it during multiplayer frames.
    var backgroundLayer = createLayer(paintBackground);
    var floorLayer = createLayer(paintFloor);

    root.EscapeHubRoom1Art = {
        drawBackground: function (ctx) {
            ctx.drawImage(backgroundLayer, 0, 0);
        },
        drawFloor: function (ctx) {
            ctx.drawImage(floorLayer, 0, 0);
        }
    };

})(window);
