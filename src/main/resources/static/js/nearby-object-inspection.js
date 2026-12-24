(function () {
    'use strict';
    class NearbyObjectInspection {
        constructor() {
            this.canvas = document.getElementById('room-canvas');
            this.dialog = document.getElementById('object-inspection-dialog');
            this.closeButton = document.getElementById('close-inspection-dialog');
            this.objectName = document.getElementById('inspection-object-name');
            this.objectDescription = document.getElementById('inspection-object-description');
            this.pending = false;
            this.interactionDistance = 75;
            this.puzzleTargets = [
                { left: 272, right: 314, top: 207, bottom: 239,
                    puzzleId: 'element-sequence', prompt: 'Άνοιγμα παζλ στοιχείων' },
                { left: 725, right: 850, top: 500, bottom: 555,
                    puzzleId: 'historical-images', prompt: 'Άνοιγμα εικόνων Wikimedia' },
                { left: 420, right: 540, top: 335, bottom: 395,
                    puzzleId: 'switch-sequence', prompt: 'Άνοιγμα ηλεκτρικού πίνακα' },
                { left: 77, right: 100, top: 190, bottom: 254,
                    puzzleId: 'caesar-secret', prompt: 'Άνοιγμα κρυπτογραφημένου μηνύματος' }
            ];
            this.triadStations = [
                {left: 190, right: 340, top: 395, bottom: 450, actionId: 'west-station', label: 'δυτικό'},
                {left: 420, right: 540, top: 335, bottom: 395, actionId: 'center-station', label: 'κεντρικό'},
                {left: 725, right: 850, top: 500, bottom: 555, actionId: 'east-station', label: 'ανατολικό'}
            ];
            this.chest = { left: 680, right: 820, top: 195, bottom: 305 };
            if (!this.canvas || !this.dialog) return;
            this.createInteractionPrompt();
            this.closeButton.addEventListener('click', () => this.dialog.close());
            this.dialog.addEventListener('click', (event) => {
                if (event.target === this.dialog) this.dialog.close();
            });
            window.addEventListener('keydown', (event) => {
                if (event.target && (event.target.tagName === 'INPUT' ||
                    event.target.tagName === 'TEXTAREA')) return;
                if (event.code !== 'KeyE') return;
                event.preventDefault();

                var station = this.nearestTriadStation();
                if (event.shiftKey && station) {
                    if (typeof window.EscapeHubSubmitPuzzleAction === 'function') {
                        window.EscapeHubSubmitPuzzleAction('triad-keys', station.actionId);
                    }
                    return;
                }
                var target = this.nearestPuzzleTarget();
                if (target) {
                    if (typeof window.EscapeHubFocusPuzzle === 'function') {
                        window.EscapeHubFocusPuzzle(target.puzzleId);
                    }
                } else if (this.isPlayerNearChest()) {
                    if (typeof window.EscapeHubFocusPuzzle === 'function') {
                        window.EscapeHubFocusPuzzle('chest');
                    }
                }
            });
            this.updateInterval = window.setInterval(() => this.updateInteractionPrompt(), 100);
            this.updateInteractionPrompt();
        }
        createInteractionPrompt() {
            this.prompt = document.createElement('div');
            this.prompt.className = 'interaction-prompt';
            this.prompt.textContent = 'E — Εξέταση αντικειμένου';
            this.prompt.hidden = true;
            this.canvas.insertAdjacentElement('afterend', this.prompt);
        }
        isPlayerNearTarget(object) {
            if (typeof window.escapeHubGetPlayerPosition !== 'function') return false;
            const player = window.escapeHubGetPlayerPosition();
            const closestX = Math.max(object.left, Math.min(player.x, object.right));
            const closestY = Math.max(object.top, Math.min(player.y, object.bottom));
            const dx = player.x - closestX, dy = player.y - closestY;
            return Math.sqrt(dx * dx + dy * dy) <= this.interactionDistance;
        }
        nearestPuzzleTarget() {
            return this.puzzleTargets.find((object) => this.isPlayerNearTarget(object)) || null;
        }
        nearestTriadStation() {
            return this.triadStations.find((station) => this.isPlayerNearTarget(station)) || null;
        }
        isPlayerNearChest() {
            if (typeof window.escapeHubGetPlayerPosition !== 'function') return false;
            const player = window.escapeHubGetPlayerPosition();
            const closestX = Math.max(this.chest.left, Math.min(player.x, this.chest.right));
            const closestY = Math.max(this.chest.top, Math.min(player.y, this.chest.bottom));
            const dx = player.x - closestX, dy = player.y - closestY;
            return Math.sqrt(dx * dx + dy * dy) <= this.interactionDistance;
        }
        updateInteractionPrompt() {
            if (this.dialog.open || this.pending) {
                this.prompt.hidden = true;
                return;
            }

            const target = this.nearestPuzzleTarget();
            if (target) {
                this.prompt.textContent = 'E — ' + target.prompt;
                const station = this.nearestTriadStation();
                if (station) this.prompt.textContent += ' · Shift+E — Σταθμός ' + station.label;
                this.prompt.hidden = false;
            } else if (this.nearestTriadStation()) {
                this.prompt.textContent = 'Shift+E — Ενεργοποίηση σταθμού ομάδας';
                this.prompt.hidden = false;
            } else if (this.isPlayerNearChest()) {
                this.prompt.textContent = 'E — Άνοιγμα γρίφου σεντουκιού';
                this.prompt.hidden = false;
            } else {
                this.prompt.hidden = true;
            }
        }
    }
    window.NearbyObjectInspection = NearbyObjectInspection;
    // Browser bootstrapping is optional so the component can be loaded by Node tests.
    if (typeof document.addEventListener === 'function') {
        document.addEventListener('DOMContentLoaded', () => new NearbyObjectInspection());
    }
})();
