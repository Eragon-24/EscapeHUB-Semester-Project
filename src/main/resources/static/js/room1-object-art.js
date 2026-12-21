
(function (root) {
    'use strict';

    var room = root.EscapeHubRoom1;
    if (!room) return;

    function rect(ctx, x, y, w, h, fill, stroke, lineWidth) {
        ctx.fillStyle = fill;
        ctx.fillRect(x, y, w, h);

        if (stroke) {
            ctx.strokeStyle = stroke;
            ctx.lineWidth = lineWidth || 1;
            ctx.strokeRect(x, y, w, h);
        }
    }

    function gradient(ctx, top, bottom, color1, color2) {
        var g = ctx.createLinearGradient(0, top, 0, bottom);
        g.addColorStop(0, color1);
        g.addColorStop(1, color2);
        return g;
    }

    function circle(ctx, x, y, radius, fill, stroke) {
        ctx.beginPath();
        ctx.arc(x, y, radius, 0, Math.PI * 2);
        ctx.fillStyle = fill;
        ctx.fill();

        if (stroke) {
            ctx.strokeStyle = stroke;
            ctx.lineWidth = 0.012;
            ctx.stroke();
        }
    }

    function shadow(ctx) {
        ctx.fillStyle = 'rgba(0,0,0,0.42)';
        ctx.beginPath();
        ctx.ellipse(0.5, 0.88, 0.47, 0.09, 0, 0, Math.PI * 2);
        ctx.fill();
    }

    function roundedPanel(ctx, x, y, w, h, color, border) {
        ctx.beginPath();
        ctx.roundRect(x, y, w, h, 0.035);
        ctx.fillStyle = color;
        ctx.fill();
        ctx.strokeStyle = border;
        ctx.lineWidth = 0.018;
        ctx.stroke();
    }

    // Every painter uses its own normalized 0..1 drawing area.
    function install(id, painter) {
        room.setPainter(id, function (ctx, item) {
            ctx.save();
            ctx.translate(item.x, item.y);
            ctx.scale(item.w, item.h);

            painter(ctx);

            ctx.restore();
            return true;
        });
    }

    // 1. Old wooden laboratory bench.
    install('lab-bench', function (ctx) {
        shadow(ctx);

        rect(ctx, 0.08, 0.55, 0.13, 0.32, '#33271e');
        rect(ctx, 0.79, 0.55, 0.13, 0.32, '#33271e');

        rect(ctx, 0.04, 0.12, 0.92, 0.72,
            gradient(ctx, 0.12, 0.84, '#846044', '#493426'),
            '#2a211b', 0.035);

        // Worn wooden planks.
        ctx.strokeStyle = 'rgba(35,22,14,0.65)';
        ctx.lineWidth = 0.012;
        [0.29, 0.48, 0.68].forEach(function (y) {
            ctx.beginPath();
            ctx.moveTo(0.08, y);
            ctx.lineTo(0.92, y);
            ctx.stroke();
        });

        ctx.strokeStyle = 'rgba(207,160,103,0.35)';
        ctx.beginPath();
        ctx.moveTo(0.12, 0.2);
        ctx.lineTo(0.36, 0.18);
        ctx.moveTo(0.6, 0.57);
        ctx.lineTo(0.87, 0.54);
        ctx.stroke();

        // Drawer fronts.
        for (var i = 0; i < 3; i++) {
            rect(ctx, 0.14 + i * 0.25, 0.72, 0.2, 0.09,
                '#392a20', '#98704a', 0.009);
            circle(ctx, 0.24 + i * 0.25, 0.765, 0.012, '#b89966');
        }

        // Old metal tray and glass equipment.
        rect(ctx, 0.68, 0.2, 0.19, 0.18, '#303c3e', '#929c91', 0.012);
        rect(ctx, 0.72, 0.23, 0.045, 0.105, '#768e87', '#b6c4b8', 0.008);
        rect(ctx, 0.79, 0.23, 0.045, 0.105, '#526b69', '#b6c4b8', 0.008);

        circle(ctx, 0.15, 0.25, 0.018, '#242b29');
        circle(ctx, 0.89, 0.73, 0.018, '#242b29');
    });

    // 2. Open notebook.
    install('notebook', function (ctx) {
        shadow(ctx);

        roundedPanel(ctx, 0.04, 0.08, 0.92, 0.82, '#594333', '#2c211b');

        rect(ctx, 0.09, 0.13, 0.39, 0.7, '#c7b995', '#eee0bd', 0.012);
        rect(ctx, 0.52, 0.13, 0.39, 0.7, '#d7cba7', '#eee0bd', 0.012);

        rect(ctx, 0.48, 0.12, 0.04, 0.73, '#49352a');

        ctx.strokeStyle = 'rgba(82,72,54,0.52)';
        ctx.lineWidth = 0.012;

        for (var i = 0; i < 5; i++) {
            ctx.beginPath();
            ctx.moveTo(0.14, 0.28 + i * 0.1);
            ctx.lineTo(0.42, 0.28 + i * 0.1);
            ctx.moveTo(0.58, 0.28 + i * 0.1);
            ctx.lineTo(0.84, 0.28 + i * 0.1);
            ctx.stroke();
        }

        ctx.strokeStyle = '#793d34';
        ctx.lineWidth = 0.025;
        ctx.beginPath();
        ctx.moveTo(0.62, 0.27);
        ctx.lineTo(0.79, 0.21);
        ctx.lineTo(0.72, 0.38);
        ctx.stroke();
    });

    // 3. Locked wooden chest.
    install('chest', function (ctx) {
        shadow(ctx);

        roundedPanel(ctx, 0.06, 0.1, 0.88, 0.78, '#432b20', '#211a16');

        rect(ctx, 0.1, 0.15, 0.8, 0.65,
            gradient(ctx, 0.15, 0.8, '#93613a', '#51331f'),
            '#bd8b52', 0.025);

        // Wooden bands.
        [0.27, 0.7].forEach(function (x) {
            rect(ctx, x, 0.15, 0.055, 0.65, '#292d2d', '#a28b64', 0.009);
        });

        rect(ctx, 0.435, 0.36, 0.13, 0.29, '#252d30', '#d2ad63', 0.018);
        rect(ctx, 0.465, 0.41, 0.07, 0.17, '#b68b49', '#4b3924', 0.012);

        [0.13, 0.85].forEach(function (x) {
            circle(ctx, x, 0.21, 0.018, '#bca06e');
            circle(ctx, x, 0.73, 0.018, '#bca06e');
        });

        ctx.strokeStyle = 'rgba(30,18,12,0.7)';
        ctx.lineWidth = 0.012;
        ctx.beginPath();
        ctx.moveTo(0.1, 0.47);
        ctx.lineTo(0.9, 0.47);
        ctx.stroke();
    });

    // 4. Chemical shelf with bottles.
    install('chem-shelf', function (ctx) {
        shadow(ctx);

        rect(ctx, 0.04, 0.12, 0.92, 0.75, '#222d31', '#879399', 0.025);
        rect(ctx, 0.08, 0.2, 0.84, 0.12, '#59666a', '#a4ada8', 0.012);
        rect(ctx, 0.08, 0.68, 0.84, 0.12, '#59666a', '#a4ada8', 0.012);

        var colors = ['#7a8b72', '#8e6d4c', '#526d76', '#8b7660', '#667b63'];

        for (var i = 0; i < 5; i++) {
            var x = 0.13 + i * 0.16;

            rect(ctx, x, 0.32, 0.09, 0.3, colors[i], '#c3c4a7', 0.012);
            rect(ctx, x + 0.02, 0.23, 0.05, 0.1, '#a49a7c', '#d0c8ac', 0.008);
            rect(ctx, x + 0.025, 0.43, 0.04, 0.07, 'rgba(205,196,145,0.38)');
        }

        rect(ctx, 0.06, 0.08, 0.88, 0.08, '#394449', '#a4ada8', 0.012);
    });

    // 5. Fume hood.
    install('fume-hood', function (ctx) {
        shadow(ctx);

        roundedPanel(ctx, 0.05, 0.08, 0.9, 0.84, '#36464a', '#9aabad');

        rect(ctx, 0.12, 0.16, 0.76, 0.48, '#17282b', '#92a7a5', 0.018);

        var glass = ctx.createLinearGradient(0, 0.16, 0, 0.64);
        glass.addColorStop(0, 'rgba(114,164,157,0.38)');
        glass.addColorStop(1, 'rgba(28,66,66,0.7)');

        rect(ctx, 0.16, 0.2, 0.68, 0.4, glass, '#9cb8b2', 0.012);

        rect(ctx, 0.12, 0.68, 0.76, 0.15, '#202d30', '#778d8d', 0.015);

        for (var i = 0; i < 3; i++) {
            circle(ctx, 0.3 + i * 0.2, 0.755, 0.035,
                i === 1 ? '#b77c44' : '#587b78', '#bcc5b8');
        }

        rect(ctx, 0.38, 0.06, 0.24, 0.07, '#657477', '#a7b3af', 0.01);
    });

    // 6. Electrical power console.
    install('power-console', function (ctx) {
        shadow(ctx);

        roundedPanel(ctx, 0.04, 0.1, 0.92, 0.8, '#26353b', '#91a5a7');

        rect(ctx, 0.12, 0.18, 0.52, 0.46, '#111d21', '#758b8e', 0.018);

        var screen = ctx.createLinearGradient(0, 0.2, 0, 0.62);
        screen.addColorStop(0, '#294b4a');
        screen.addColorStop(1, '#0f292b');
        rect(ctx, 0.16, 0.22, 0.44, 0.37, screen);

        ctx.strokeStyle = '#73b0a2';
        ctx.lineWidth = 0.018;
        ctx.beginPath();
        ctx.moveTo(0.22, 0.48);
        ctx.lineTo(0.32, 0.39);
        ctx.lineTo(0.42, 0.45);
        ctx.lineTo(0.54, 0.3);
        ctx.stroke();

        for (var i = 0; i < 4; i++) {
            circle(ctx, 0.73, 0.24 + i * 0.15, 0.035,
                i === 0 ? '#a64b3c' : '#587f72', '#b6b7a0');
        }

        rect(ctx, 0.2, 0.72, 0.4, 0.09, '#11191d', '#859497', 0.012);
    });

    // 7. Laboratory experiment table.
    install('lab-table', function (ctx) {
        shadow(ctx);

        rect(ctx, 0.08, 0.2, 0.84, 0.64, '#29363b', '#91a0a0', 0.025);
        rect(ctx, 0.13, 0.25, 0.74, 0.52, '#3f4b4d', '#b3b4a5', 0.012);

        // Metal tray.
        rect(ctx, 0.2, 0.34, 0.34, 0.31, '#20292b', '#9ca7a0', 0.012);

        // Test tubes.
        for (var i = 0; i < 4; i++) {
            rect(ctx, 0.25 + i * 0.065, 0.39, 0.035, 0.19,
                ['#718d70', '#9a7652', '#647f8b', '#7b8b68'][i],
                '#c1c6b7', 0.008);
            rect(ctx, 0.245 + i * 0.065, 0.35, 0.045, 0.045, '#aeb7a7');
        }

        // Flask.
        circle(ctx, 0.72, 0.5, 0.105, '#78958a', '#c4cbb9');
        rect(ctx, 0.69, 0.29, 0.06, 0.17, '#879f94', '#c4cbb9', 0.008);
        rect(ctx, 0.68, 0.27, 0.08, 0.045, '#3d4846');
    });


    // 8. Old CRT computer — rear side visible to the player.
    install('old-computer', function (ctx) {
        shadow(ctx);

        // Main rear casing.
        roundedPanel(
            ctx, 0.06, 0.08, 0.88, 0.78,
            '#35403f', '#9aa39a'
        );

        // Bulky CRT housing.
        ctx.beginPath();
        ctx.moveTo(0.19, 0.12);
        ctx.lineTo(0.81, 0.12);
        ctx.lineTo(0.88, 0.24);
        ctx.lineTo(0.88, 0.66);
        ctx.lineTo(0.78, 0.79);
        ctx.lineTo(0.22, 0.79);
        ctx.lineTo(0.12, 0.66);
        ctx.lineTo(0.12, 0.24);
        ctx.closePath();

        ctx.fillStyle = gradient(
            ctx, 0.12, 0.79, '#58615b', '#252e30'
        );
        ctx.fill();

        ctx.strokeStyle = '#a0a69a';
        ctx.lineWidth = 0.018;
        ctx.stroke();

        // Central raised rear casing.
        roundedPanel(
            ctx, 0.27, 0.19, 0.46, 0.44,
            '#293436', '#788782'
        );

        // Cooling vents.
        ctx.fillStyle = '#111c1f';
        ctx.strokeStyle = '#71817a';
        ctx.lineWidth = 0.008;

        for (var i = 0; i < 7; i++) {
            ctx.fillRect(0.34 + i * 0.045, 0.27, 0.025, 0.22);
        }

        // Ventilation openings on the sides.
        for (var j = 0; j < 4; j++) {
            rect(
                ctx, 0.16, 0.28 + j * 0.065,
                0.055, 0.025, '#172225'
            );
            rect(
                ctx, 0.785, 0.28 + j * 0.065,
                0.055, 0.025, '#172225'
            );
        }

        // Rear connection panel.
        roundedPanel(
            ctx, 0.37, 0.68, 0.26, 0.1,
            '#192426', '#82918a'
        );

        // Cable connectors.
        for (var k = 0; k < 3; k++) {
            circle(
                ctx, 0.43 + k * 0.07, 0.73,
                0.018, '#b18b54', '#222b29'
            );
        }

        // Power cable leaving the rear of the computer.
        ctx.strokeStyle = '#11191b';
        ctx.lineWidth = 0.035;
        ctx.beginPath();
        ctx.moveTo(0.5, 0.78);
        ctx.lineTo(0.5, 0.87);
        ctx.lineTo(0.68, 0.91);
        ctx.stroke();

        ctx.strokeStyle = '#65736e';
        ctx.lineWidth = 0.008;
        ctx.stroke();

        // Small manufacturer's label.
        rect(ctx, 0.38, 0.14, 0.24, 0.045, '#b4aa88');
        ctx.fillStyle = '#353c37';
        ctx.font = '0.035px monospace';
        ctx.textAlign = 'center';
        ctx.fillText('CRT MODEL 1987', 0.5, 0.173);

        // Worn casing screws.
        [
            [0.12, 0.19], [0.88, 0.19],
            [0.12, 0.72], [0.88, 0.72]
        ].forEach(function (point) {
            circle(ctx, point[0], point[1], 0.018, '#1b2425', '#a0a69a');
        });
    });


    // 9. Wooden crates.
    install('crates', function (ctx) {
        shadow(ctx);

        rect(ctx, 0.04, 0.12, 0.55, 0.72, '#5d432c', '#ad8051', 0.025);
        rect(ctx, 0.43, 0.05, 0.53, 0.82, '#6d4e31', '#bd8c57', 0.025);

        ctx.strokeStyle = '#33271e';
        ctx.lineWidth = 0.025;

        [0.3, 0.48, 0.66].forEach(function (y) {
            ctx.beginPath();
            ctx.moveTo(0.08, y);
            ctx.lineTo(0.55, y);
            ctx.moveTo(0.47, y - 0.06);
            ctx.lineTo(0.92, y - 0.06);
            ctx.stroke();
        });

        ctx.strokeStyle = '#c49a64';
        ctx.lineWidth = 0.035;
        ctx.beginPath();
        ctx.moveTo(0.48, 0.12);
        ctx.lineTo(0.9, 0.75);
        ctx.moveTo(0.9, 0.12);
        ctx.lineTo(0.48, 0.75);
        ctx.stroke();
    });

    // 10. Wall-mounted terminal.
    install('wall-terminal', function (ctx) {
        roundedPanel(ctx, 0.06, 0.03, 0.88, 0.94, '#28363a', '#9aa8a6');

        rect(ctx, 0.17, 0.1, 0.66, 0.45, '#101e22', '#77928e', 0.018);
        rect(ctx, 0.23, 0.17, 0.54, 0.29, '#31544f');

        circle(ctx, 0.5, 0.31, 0.06, '#83a68c');

        for (var i = 0; i < 3; i++) {
            rect(ctx, 0.2, 0.65 + i * 0.09, 0.6, 0.035, '#87958c');
        }

        circle(ctx, 0.5, 0.91, 0.025, '#b34c40');
    });

    // 11. Blackboard.
    install('blackboard', function (ctx) {
        rect(ctx, 0.01, 0.08, 0.98, 0.84, '#363f3c', '#a0a69a', 0.035);
        rect(ctx, 0.04, 0.15, 0.92, 0.65, '#172624', '#71847a', 0.012);

        ctx.strokeStyle = 'rgba(209,214,190,0.72)';
        ctx.lineWidth = 0.018;

        ctx.beginPath();
        ctx.moveTo(0.12, 0.34);
        ctx.lineTo(0.26, 0.27);
        ctx.lineTo(0.4, 0.34);
        ctx.moveTo(0.52, 0.28);
        ctx.lineTo(0.68, 0.4);
        ctx.lineTo(0.83, 0.27);
        ctx.moveTo(0.2, 0.6);
        ctx.lineTo(0.42, 0.58);
        ctx.lineTo(0.55, 0.67);
        ctx.stroke();
    });

    // 12. Aged safety poster.
    install('wall-poster', function (ctx) {
        rect(ctx, 0.07, 0.02, 0.86, 0.96, '#9d906f', '#d1c19a', 0.025);
        rect(ctx, 0.13, 0.08, 0.74, 0.84, '#c9bb91', '#574c3c', 0.012);

        ctx.fillStyle = '#713d30';
        ctx.beginPath();
        ctx.moveTo(0.5, 0.2);
        ctx.lineTo(0.76, 0.55);
        ctx.lineTo(0.24, 0.55);
        ctx.closePath();
        ctx.fill();

        circle(ctx, 0.5, 0.43, 0.035, '#e0cf9f');

        for (var i = 0; i < 4; i++) {
            rect(ctx, 0.24, 0.66 + i * 0.06, 0.52, 0.018, '#76694f');
        }
    });

})(window);
