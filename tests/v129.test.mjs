// v129: the "new version" toast in every language, and the home-page "Live Chat" button text.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join, dirname } from 'node:path';
import vm from 'node:vm';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const read = (f) => readFileSync(join(root, f), 'utf8');
const codes = readdirSync(join(root, 'i18n')).filter((f) => f.endsWith('.json')).map((f) => f.slice(0, -5));

// run sw-register.js with a fake browser and return the toast it builds for a waiting worker
function toastFor(lang) {
    const mk = (tag) => ({
        tag, className: '', textContent: '', type: '', disabled: false, children: [],
        setAttribute() {}, append(...c) { this.children.push(...c); }, remove() {},
    });
    const body = { children: [], appendChild(e) { this.children.push(e); } };
    const sw = {
        controller: {},
        register: () => Promise.resolve({ waiting: { postMessage() {} }, addEventListener() {} }),
        addEventListener() {},
    };
    const ctx = {
        navigator: { serviceWorker: sw },
        document: { documentElement: { lang }, createElement: mk, body },
        location: { reload() {} },
    };
    vm.runInNewContext(read('sw-register.js'), ctx);
    return new Promise((res) => setTimeout(() => res(body.children[0]), 20));
}

test('sw-register.js: the update toast exists in English and in every i18n language', async () => {
    const en = await toastFor('en');
    assert.equal(en.children[0].textContent, 'A new version is available.');
    for (const c of [...codes, 'zh']) {
        const t = await toastFor(c);
        assert.ok(t, 'no toast for ' + c);
        assert.notEqual(t.children[0].textContent, en.children[0].textContent, c + ' still shows the English message');
        assert.notEqual(t.children[1].textContent, 'Update', c + ' still shows the English button');
    }
});

test('i18n: the home-page "Live Chat" button text is translated in every language', () => {
    assert.match(read('index.html'), />Live Chat<\/a>/);
    for (const c of codes) {
        const d = JSON.parse(read('i18n/' + c + '.json'));
        assert.ok(d['Live Chat'] && d['Live Chat'] !== 'Live Chat', c + ' lacks "Live Chat"');
    }
});
