'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const sourcePath = path.join(__dirname, '../../main/resources/static/js/puzzle-submit.js');
const source = fs.readFileSync(sourcePath, 'utf8');

function createElement(tagName) {
    let textContent = '';
    return {
        tagName: tagName.toUpperCase(),
        children: [],
        attributes: {},
        classList: {add() {}},
        get textContent() {
            return textContent + this.children.map((child) => child.textContent || '').join('');
        },
        set textContent(value) {
            textContent = value;
            this.children = [];
        },
        appendChild(child) {
            this.children.push(child);
            return child;
        },
        addEventListener() {},
        setAttribute(name, value) {
            this.attributes[name] = value;
        },
        getAttribute(name) {
            return this.attributes[name] || null;
        },
        removeAttribute(name) {
            delete this.attributes[name];
        }
    };
}

test('renders element references in the notebook clue order', async () => {
    const puzzleCard = {getAttribute: (name) => name === 'data-session-id' ? 'test-session' : null};
    const puzzleList = createElement('div');
    const document = {
        getElementById(id) {
            if (id === 'puzzle-card') return puzzleCard;
            if (id === 'puzzle-list') return puzzleList;
            return null;
        },
        querySelector() {
            return null;
        },
        createElement,
        createTextNode(textContent) {
            return {textContent};
        }
    };
    const window = {addEventListener() {}};
    const fetch = () => Promise.resolve({
        ok: true,
        json: () => Promise.resolve([{
            id: 'element-sequence',
            prompt: 'Enter the atomic numbers in clue order.'
        }])
    });

    vm.runInNewContext(source, {document, window, fetch, encodeURIComponent});
    await new Promise((resolve) => setImmediate(resolve));

    const referenceList = puzzleList.children[0].children.find((child) => child.tagName === 'UL');
    const names = referenceList.children.map((item) => item.children[0].textContent.split(' ')[0]);
    assert.deepEqual(names, ['Hydrogen', 'Carbon', 'Nitrogen', 'Oxygen']);
});

test('loads fixed Commons files and displays their attribution and license', async () => {
    const puzzleList = createElement('div');
    const requests = [];
    const document = {
        getElementById(id) {
            if (id === 'puzzle-card') return {getAttribute: () => 'test-session'};
            if (id === 'puzzle-list') return puzzleList;
            return null;
        },
        querySelector() {
            return null;
        },
        createElement,
        createTextNode(textContent) {
            return {textContent};
        }
    };
    const window = {addEventListener() {}};
    const fetch = (url) => {
        requests.push(url);
        if (url.startsWith('/game-sessions/')) {
            return Promise.resolve({
                ok: true,
                json: () => Promise.resolve([{id: 'historical-images', prompt: 'Order the images.'}])
            });
        }
        return Promise.resolve({
            ok: true,
            json: () => Promise.resolve({
                query: {
                    pages: {
                        123: {
                            imageinfo: [{
                                thumburl: 'https://upload.wikimedia.org/example.jpg',
                                extmetadata: {
                                    Artist: {value: 'Fixture Artist'},
                                    LicenseShortName: {value: 'CC BY 4.0'},
                                    LicenseUrl: {value: 'http://creativecommons.org/licenses/by/4.0/'}
                                }
                            }]
                        }
                    }
                }
            })
        });
    };

    vm.runInNewContext(source, {document, window, fetch, encodeURIComponent});
    await new Promise((resolve) => setImmediate(resolve));

    const imageList = puzzleList.children[0].children.find((child) => child.className === 'historical-image-list');
    const requestedFiles = requests.slice(1).map((url) => new URL(url).searchParams.get('titles'));
    assert.deepEqual(requestedFiles, [
        'File:Classic shot of the ENIAC (full resolution).jpg',
        'File:Lipperhey.jpg',
        'File:Babbages difference engine 1832.jpg',
        'File:NewcomenEngColrTredgold.jpg'
    ]);

    imageList.children.forEach((card) => {
        const attribution = card.children.find((child) => child.className === 'historical-image-attribution');
        const licenseLink = attribution.children[0];
        assert.match(attribution.textContent, /Fixture Artist/);
        assert.match(attribution.textContent, /CC BY 4\.0/);
        assert.equal(licenseLink.href, 'https://creativecommons.org/licenses/by/4.0/');
    });
});
