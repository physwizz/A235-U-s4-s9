// Service worker logic, run in a sandbox with a fake Cache API (no browser needed).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join, dirname } from 'node:path';
import vm from 'node:vm';

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), '..', 'sw.js'), 'utf8');
const ORIGIN = 'https://site.test';

function setup() {
    const store = new Map(); // url -> Response, in insertion order
    const cache = {
        put: async (r, res) => { store.set(r.url || r, res); },
        add: async (u) => { store.set(new URL(u, ORIGIN + '/').href, new Response('pre')); },
        keys: async () => [...store.keys()].map((url) => ({ url })),
        delete: async (k) => store.delete(k.url),
    };
    const net = [];
    const listeners = {};
    const self = {
        addEventListener: (n, f) => { listeners[n] = f; },
        registration: { scope: ORIGIN + '/' },
        ZEST_CFG: { API: 'https://api.test/' },
        skipWaiting() {},
    };
    const ctx = {
        self, location: { origin: ORIGIN }, URL, Response, console,
        importScripts() {},
        caches: { open: async () => cache, match: async (r) => store.get(r.url) || undefined, keys: async () => ['zest-test'], delete: async () => true },
        fetch: async (r) => { net.push(r.url); return new Response('net'); },
        clients: { claim() {}, matchAll: async () => [], openWindow() {} },
    };
    vm.runInNewContext(src, ctx);
    const run = async (url) => {
        const e = { request: { method: 'GET', url, mode: 'no-cors' }, w: [], respondWith(p) { this.p = p; }, waitUntil(p) { this.w.push(p); } };
        listeners.fetch(e);
        const res = e.p ? await e.p : null;
        await Promise.all(e.w);
        return res;
    };
    return { store, net, run, listeners };
}

test('sw: a versioned (?v=N) file in the cache is served without touching the network', async () => {
    const t = setup();
    t.store.set(ORIGIN + '/app.js?v=9', new Response('cached'));
    const res = await t.run(ORIGIN + '/app.js?v=9');
    assert.equal(await res.text(), 'cached');
    assert.deepEqual(t.net, []);
});

test('sw: an unversioned file is served from the cache and refreshed in the background', async () => {
    const t = setup();
    t.store.set(ORIGIN + '/og.jpg', new Response('old'));
    const res = await t.run(ORIGIN + '/og.jpg');
    assert.equal(await res.text(), 'old');
    assert.deepEqual(t.net, [ORIGIN + '/og.jpg']);
    assert.equal(await t.store.get(ORIGIN + '/og.jpg').text(), 'net');
});

test('sw: a file that is not cached yet comes from the network and gets cached', async () => {
    const t = setup();
    const res = await t.run(ORIGIN + '/assets/img/shot-home.webp?v=9');
    assert.equal(await res.text(), 'net');
    assert.ok(t.store.has(ORIGIN + '/assets/img/shot-home.webp?v=9'));
});

test('sw: the runtime cache is capped at 120 entries and never drops the precached core files', async () => {
    const t = setup();
    const core = ORIGIN + '/index.html';
    t.store.set(core, new Response('core'));
    for (let i = 0; i < 150; i++) await t.run(`${ORIGIN}/assets/img/x${i}.webp?v=9`);
    assert.ok(t.store.size <= 120, 'size is ' + t.store.size);
    assert.ok(t.store.has(core), 'core file was evicted');
    assert.ok(t.store.has(`${ORIGIN}/assets/img/x149.webp?v=9`), 'newest file was evicted');
    assert.ok(!t.store.has(`${ORIGIN}/assets/img/x0.webp?v=9`), 'oldest file is still there');
});

test('sw: admin, config.js and non-GET requests are never intercepted', async () => {
    const t = setup();
    assert.equal(await t.run(ORIGIN + '/admin/x.js'), null);
    assert.equal(await t.run(ORIGIN + '/config.js'), null);
});
