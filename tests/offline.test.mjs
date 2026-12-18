// offline.js, run in a sandbox with a fake DOM (no browser needed).
// Regression: the "reload when the connection is back" listener used to be registered AFTER an early return,
// so a visitor who had never saved a ROM version stayed stuck on the offline page.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join, dirname } from 'node:path';
import vm from 'node:vm';

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), '..', 'offline.js'), 'utf8');

function run(zlast, lang = 'en') {
    const els = {};
    for (const id of ['o-k', 'o-h', 'o-p', 'o-a', 'last']) els[id] = { textContent: '', hidden: id === 'last' };
    const listeners = {};
    let reloads = 0;
    const ctx = {
        document: { documentElement: { lang }, title: '', getElementById: (id) => els[id] || null },
        localStorage: { getItem: (k) => (k === 'zlast' ? zlast : null) },
        addEventListener: (n, f) => { listeners[n] = f; },
        location: { reload: () => { reloads++; } },
        JSON,
    };
    vm.runInNewContext(src, ctx);
    return { els, ctx, fire: () => listeners.online && listeners.online(), get reloads() { return reloads; }, registered: !!listeners.online };
}

test('offline.js: reloads when the connection is back, with no saved ROM version', () => {
    const r = run(undefined);
    assert.equal(r.registered, true, 'the online listener must be registered');
    r.fire();
    assert.equal(r.reloads, 1);
    assert.equal(r.els.last.hidden, true, 'no version line when none was saved');
});

test('offline.js: reloads when the connection is back, with a saved ROM version (and shows it)', () => {
    const r = run(JSON.stringify({ name: 'Zest 1.0', info: 'stable' }));
    assert.equal(r.registered, true);
    assert.match(r.els.last.textContent, /Zest 1\.0 — stable/);
    assert.equal(r.els.last.hidden, false);
    r.fire();
    assert.equal(r.reloads, 1);
});

test('offline.js: broken saved data does not stop the reload listener or the page text', () => {
    const r = run('{not json');
    assert.equal(r.registered, true);
    assert.equal(r.els['o-h'].textContent, 'You are offline');
    r.fire();
    assert.equal(r.reloads, 1);
});

test('offline.js: text follows the page language', () => {
    assert.equal(run(undefined, 'ar').els['o-a'].textContent, 'الرئيسية');
    assert.equal(run(undefined, 'xx').els['o-a'].textContent, 'Home', 'unknown language falls back to English');
});
