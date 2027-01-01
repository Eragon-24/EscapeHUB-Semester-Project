/*
 * Shared player model for every room canvas (Room 1, Room 2, Room 3 and any later room).
 *
 * A room page draws a player with:
 *     EscapeHubPlayerAvatar.draw(ctx, x, y, { name: 'maria', local: false, facing: 'left' });
 *
 * (x, y) is the centre of the player's collision circle (radius 18, the same as the movement code),
 * so the model needs no change to the existing movement or collision rules. The feet stand on the
 * shadow just below the centre and the name tag floats above the head.
 *
 * The local player is always teal and labelled "Εσύ"; every other player gets a stable colour
 * derived from the username, so the same person has the same colour in every room.
 */
(function (root) {
    'use strict';

    var RADIUS = 18;
    var FACINGS = ['down', 'up', 'left', 'right'];

    var LOCAL_COLORS = { body: '#2a9d8f', outline: '#a8e6cf', hair: '#1d3b39', tag: '#2a9d8f' };

    // Remote palette: readable on the dark lab floor and different from the local teal.
    var REMOTE_COLORS = [
        { body: '#d97757', outline: '#f6c2a8', hair: '#4a2a1c', tag: '#b85c3e' },
        { body: '#8d6cc4', outline: '#d4c2f0', hair: '#2e2142', tag: '#6f52a3' },
        { body: '#d4a72c', outline: '#f3df9c', hair: '#4d3a0c', tag: '#a88219' },
        { body: '#4f8fd6', outline: '#bcd7f5', hair: '#16304d', tag: '#3a72b3' },
        { body: '#c95b8b', outline: '#f2bdd4', hair: '#45182b', tag: '#a6436f' },
        { body: '#6aa84f', outline: '#cbe6bd', hair: '#22381a', tag: '#4f8a37' }
    ];

    var SKIN = '#f1c9a0';
    var SKIN_SHADE = '#d9a982';
    var LEGS = '#27303a';

    function hashName(name) {
        var text = String(name || '').toLowerCase();
        var hash = 0;
        for (var i = 0; i < text.length; i++) {
            hash = (hash * 31 + text.charCodeAt(i)) % 2147483647;
        }
        return hash;
    }

    function colorsFor(name, local) {
        if (local) {
            return LOCAL_COLORS;
        }
        return REMOTE_COLORS[hashName(name) % REMOTE_COLORS.length];
    }

    function normalizeFacing(facing) {
        return FACINGS.indexOf(facing) === -1 ? 'down' : facing;
    }

    /** Returns the facing for a movement step, or the previous facing when the player did not move. */
    function facingFor(dx, dy, previous) {
        if (Math.abs(dx) > Math.abs(dy)) {
            return dx < 0 ? 'left' : 'right';
        }
        if (dy !== 0) {
            return dy < 0 ? 'up' : 'down';
        }
        return normalizeFacing(previous);
    }

    function fillRoundRect(ctx, x, y, w, h, r) {
        ctx.beginPath();
        if (typeof ctx.roundRect === 'function') {
            ctx.roundRect(x, y, w, h, r);
        } else {
            ctx.rect(x, y, w, h);
        }
        ctx.fill();
    }

    function drawShadow(ctx, x, y) {
        ctx.fillStyle = 'rgba(15, 18, 20, 0.55)';
        ctx.beginPath();
        ctx.ellipse(x, y + 16, 16, 6, 0, 0, Math.PI * 2);
        ctx.fill();
    }

    function drawLegs(ctx, x, y, facing) {
        ctx.fillStyle = LEGS;
        if (facing === 'left' || facing === 'right') {
            var shift = facing === 'left' ? -2 : 2;
            fillRoundRect(ctx, x - 6 + shift, y + 4, 5, 12, 2);
            fillRoundRect(ctx, x + 1 + shift, y + 4, 5, 12, 2);
        } else {
            fillRoundRect(ctx, x - 7, y + 4, 6, 12, 2);
            fillRoundRect(ctx, x + 1, y + 4, 6, 12, 2);
        }
    }

    function drawBody(ctx, x, y, colors) {
        ctx.fillStyle = colors.body;
        fillRoundRect(ctx, x - 11, y - 9, 22, 17, 6);
        ctx.strokeStyle = colors.outline;
        ctx.lineWidth = 2;
        ctx.stroke();
        // Arms.
        ctx.fillStyle = colors.body;
        fillRoundRect(ctx, x - 15, y - 7, 5, 12, 2);
        fillRoundRect(ctx, x + 10, y - 7, 5, 12, 2);
        ctx.fillStyle = SKIN_SHADE;
        fillRoundRect(ctx, x - 15, y + 4, 5, 3, 1);
        fillRoundRect(ctx, x + 10, y + 4, 5, 3, 1);
    }

    function drawHead(ctx, x, y, facing, colors) {
        var headY = y - 18;
        ctx.fillStyle = SKIN;
        ctx.beginPath();
        ctx.arc(x, headY, 9, 0, Math.PI * 2);
        ctx.fill();
        ctx.strokeStyle = colors.outline;
        ctx.lineWidth = 2;
        ctx.stroke();

        // Hair: the whole head from behind, the top half from the front; from the side the hair fills the
        // head and the face is drawn on the side the player looks at.
        ctx.fillStyle = colors.hair;
        ctx.beginPath();
        if (facing === 'down') {
            ctx.arc(x, headY, 9, Math.PI, Math.PI * 2);
            ctx.closePath();
        } else {
            ctx.arc(x, headY, 9, 0, Math.PI * 2);
        }
        ctx.fill();
        if (facing === 'left' || facing === 'right') {
            var faceX = facing === 'left' ? x - 2 : x + 2;
            ctx.fillStyle = SKIN;
            ctx.beginPath();
            if (facing === 'left') {
                ctx.arc(faceX, headY + 1, 6.5, Math.PI * 0.5, Math.PI * 1.5);
            } else {
                ctx.arc(faceX, headY + 1, 6.5, Math.PI * 1.5, Math.PI * 2.5);
            }
            ctx.closePath();
            ctx.fill();
        }

        if (facing === 'up') {
            return;
        }
        ctx.fillStyle = '#1b1f24';
        if (facing === 'left') {
            ctx.fillRect(x - 6, headY + 1, 2, 3);
        } else if (facing === 'right') {
            ctx.fillRect(x + 4, headY + 1, 2, 3);
        } else {
            ctx.fillRect(x - 4, headY + 1, 2, 3);
            ctx.fillRect(x + 2, headY + 1, 2, 3);
        }
    }

    function drawNameTag(ctx, x, y, label, colors) {
        if (!label) {
            return;
        }
        ctx.font = 'bold 12px sans-serif';
        ctx.textAlign = 'center';
        var width = typeof ctx.measureText === 'function' ? ctx.measureText(label).width : label.length * 7;
        var tagY = y - 42;
        ctx.fillStyle = 'rgba(12, 16, 23, 0.78)';
        fillRoundRect(ctx, x - width / 2 - 6, tagY - 11, width + 12, 16, 6);
        ctx.fillStyle = colors.tag;
        fillRoundRect(ctx, x - width / 2 - 6, tagY + 4, width + 12, 2, 1);
        ctx.fillStyle = '#f4f7f5';
        ctx.fillText(label, x, tagY + 1);
        ctx.textAlign = 'start';
    }

    /**
     * Draws one player.
     *
     * @param ctx canvas 2D context
     * @param x centre of the collision circle
     * @param y centre of the collision circle
     * @param options { name, local, facing, label } - label defaults to "Εσύ" for the local player
     */
    function draw(ctx, x, y, options) {
        var opts = options || {};
        var local = opts.local === true;
        var facing = normalizeFacing(opts.facing);
        var colors = colorsFor(opts.name, local);
        var label = opts.label !== undefined ? opts.label : (local ? 'Εσύ' : opts.name);

        ctx.save();
        drawShadow(ctx, x, y);
        drawLegs(ctx, x, y, facing);
        if (facing === 'up') {
            drawHead(ctx, x, y, facing, colors);
            drawBody(ctx, x, y, colors);
        } else {
            drawBody(ctx, x, y, colors);
            drawHead(ctx, x, y, facing, colors);
        }
        drawNameTag(ctx, x, y, label, colors);
        ctx.restore();
    }

    root.EscapeHubPlayerAvatar = {
        RADIUS: RADIUS,
        draw: draw,
        colorsFor: colorsFor,
        facingFor: facingFor
    };
})(typeof window !== 'undefined' ? window : globalThis);
