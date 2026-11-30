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
            this.notebook = { x: 293, y: 223, id: 'Ξ Ξ±Ξ»ΞΉΟ Ξ£Ξ·ΞΌΞµΞΉΟ‰ΞΌΞ±Ο„Ξ¬ΟΞΉΞΏ', name: 'Ξ£Ξ·ΞΌΞµΞΉΟ‰ΞΌΞ±Ο„Ξ¬ΟΞΉΞΏ' };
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

                if (this.isPlayerNearNotebook()) {
                    this.requestInspection(this.notebook.id);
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
            this.prompt.textContent = 'E β€” Ξ•ΞΎΞ­Ο„Ξ±ΟƒΞ· ' + this.notebook.name;
            this.prompt.hidden = true;
            this.canvas.insertAdjacentElement('afterend', this.prompt);
        }
        isPlayerNearNotebook() {
            if (typeof window.escapeHubGetPlayerPosition !== 'function') return false;
            const player = window.escapeHubGetPlayerPosition();
            const left = 272, right = 314, top = 207, bottom = 239;
            const closestX = Math.max(left, Math.min(player.x, right));
            const closestY = Math.max(top, Math.min(player.y, bottom));
            const dx = player.x - closestX, dy = player.y - closestY;
            return Math.sqrt(dx * dx + dy * dy) <= this.interactionDistance;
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

            if (this.isPlayerNearNotebook()) {
                this.prompt.textContent = 'E — Εξέταση Σημειωματάριο';
                this.prompt.hidden = false;
            } else if (this.isPlayerNearChest()) {
                this.prompt.textContent = 'E - Open chest puzzle';
                this.prompt.hidden = false;
            } else {
                this.prompt.hidden = true;
            }
        }
        requestInspection(objectId) {
            if (this.pending || this.dialog.open || !this.isPlayerNearNotebook()) return;
            this.pending = true;
            this.prompt.hidden = true;
            this.objectName.textContent = 'Ξ•ΞΎΞ­Ο„Ξ±ΟƒΞ· Ξ±Ξ½Ο„ΞΉΞΊΞµΞΉΞΌΞ­Ξ½ΞΏΟ…';
            this.objectDescription.textContent = 'ΞΞ»ΞµΞ³Ο‡ΞΏΟ‚...';
            this.dialog.showModal();
            fetch('/api/room/objects/' + encodeURIComponent(objectId) + '/inspection')
                .then((response) => {
                    if (!response.ok) throw new Error('Ξ”ΞµΞ½ Ξ®Ο„Ξ±Ξ½ Ξ΄Ο…Ξ½Ξ±Ο„Ξ® Ξ· ΞµΞΎΞ­Ο„Ξ±ΟƒΞ· Ξ±Ο…Ο„ΞΏΟ Ο„ΞΏΟ… Ξ±Ξ½Ο„ΞΉΞΊΞµΞΉΞΌΞ­Ξ½ΞΏΟ….');
                    return response.json();
                })
                .then((result) => {
                    if (typeof result.name !== 'string' || typeof result.description !== 'string')
                        throw new Error('ΞΞ· Ξ­Ξ³ΞΊΟ…ΟΞ· Ξ±Ο€Ξ¬Ξ½Ο„Ξ·ΟƒΞ· Ξ±Ο€Ο Ο„ΞΏΞ½ Ξ΄ΞΉΞ±ΞΊΞΏΞΌΞΉΟƒΟ„Ξ®.');
                    this.objectName.textContent = result.name;
                    this.objectDescription.textContent = result.description;
                })
                .catch((error) => {
                    this.objectName.textContent = 'Ξ”ΞµΞ½ Ξ®Ο„Ξ±Ξ½ Ξ΄Ο…Ξ½Ξ±Ο„Ξ® Ξ· ΞµΞΎΞ­Ο„Ξ±ΟƒΞ·';
                    this.objectDescription.textContent = error.message;
                })
                .finally(() => { this.pending = false; });
        }
    }
    window.NearbyObjectInspection = NearbyObjectInspection;
    // Browser bootstrapping is optional so the component can be loaded by Node tests.
    if (typeof document.addEventListener === 'function') {
        document.addEventListener('DOMContentLoaded', () => new NearbyObjectInspection());
    }
})();

