import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, writeFileSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawnSync } from 'node:child_process';
import worker from '../zestest/index.js';
import { sendPush, PUSH_RETRY_MS, vapid } from '../zestest/parts/push.js';
import { configWarnings } from '../zestest/monitor.js';
import { cachedTranslate } from '../zestest/parts/bot/translate.js';
import { userDayCheck, userDayRefund, CH_USER_DAY } from '../zestest/parts/bot/aichat.js';
import { backupToR2 } from '../zestest/backup.js';
import { LANGS, t } from '../zestest/parts/bot/lang.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const sub = { endpoint: 'https://fcm.googleapis.com/fcm/send/abc' };
const noSleep = async () => {};

// fetch that answers from a script: a number = HTTP status, an Error = network failure, [status, {headers}] = with headers
function scriptFetch(tt, steps) {
  const calls = [];
  tt.mock.method(globalThis, 'fetch', async (url) => {
    calls.push(String(url));
    const s = steps[Math.min(calls.length - 1, steps.length - 1)];
    if (s instanceof Error) throw s;
    const [status, headers] = Array.isArray(s) ? s : [s, {}];
    return new Response(null, { status, headers });
  });
  return calls;
}

// ---------- web push retry ----------
test('push: 429 / 5xx / network errors are retried, then it succeeds', async (tt) => {
  const env = { ZEST: fakeKV(), ADMIN_PASSWORD: 'test-password-long-enough' };
  const calls = scriptFetch(tt, [503, new TypeError('network down'), 201]);
  assert.equal(await sendPush(env, sub, [0, 0], noSleep), 201);
  assert.equal(calls.length, 3);
});

test('push: 404 / 410 / 2xx are final at once (no retry)', async (tt) => {
  for (const st of [201, 404, 410, 400]) {
    const calls = scriptFetch(tt, [st]);
    assert.equal(await sendPush({ ZEST: fakeKV(), ADMIN_PASSWORD: 'test-password-long-enough' }, sub, [0, 0], noSleep), st);
    assert.equal(calls.length, 1, 'status ' + st);
    tt.mock.restoreAll();
  }
});

test('push: gives up after the delays are used, and Retry-After is honoured (max 3 s)', async (tt) => {
  const waits = [];
  const calls = scriptFetch(tt, [[429, { 'Retry-After': '2' }], [503, { 'Retry-After': '99' }], 503]);
  assert.equal(await sendPush({ ZEST: fakeKV(), ADMIN_PASSWORD: 'test-password-long-enough' }, sub, [400, 1200], async (ms) => { waits.push(ms); }), 503);
  assert.equal(calls.length, 3);
  assert.deepEqual(waits, [2000, 3000]);
  assert.deepEqual(PUSH_RETRY_MS, [400, 1200]);
});

test('push: a network error on every attempt is thrown', async (tt) => {
  scriptFetch(tt, [new TypeError('down')]);
  await assert.rejects(sendPush({ ZEST: fakeKV(), ADMIN_PASSWORD: 'test-password-long-enough' }, sub, [0, 0], noSleep), /down/);
});

test('VAPID private key is encrypted in KV and legacy plaintext is migrated', async () => {
  const ZEST = fakeKV();
  const first = await vapid({ ZEST, SESSION_SECRET: 's'.repeat(40) });
  const stored = await ZEST.get('vapid:v3', 'json');
  assert.equal(stored.pub, first.pub);
  assert.ok(stored.jwk_sealed && !JSON.stringify(stored).includes(first.jwk.d));
  assert.equal(await ZEST.get('vapid:v2'), null);
  const second = await vapid({ ZEST, SESSION_SECRET: 's'.repeat(40) });
  assert.equal(second.pub, first.pub);
  assert.deepEqual(second.jwk, first.jwk);

  const legacy = fakeKV();
  await legacy.put('vapid:v2', JSON.stringify(first));
  const migrated = await vapid({ ZEST: legacy, SESSION_SECRET: 's'.repeat(40) });
  assert.equal(migrated.pub, first.pub);
  assert.equal(await legacy.get('vapid:v2'), null);
  assert.ok((await legacy.get('vapid:v3', 'json')).jwk_sealed);
});

test('VAPID private key is re-sealed with the current SESSION_SECRET during rotation', async () => {
  const ZEST = fakeKV();
  const old = 'o'.repeat(40), current = 'n'.repeat(40);
  const first = await vapid({ ZEST, SESSION_SECRET: old });
  const before = await ZEST.get('vapid:v3', 'json');
  const next = await vapid({ ZEST, SESSION_SECRET: current, SESSION_SECRET_PREV: old });
  const after = await ZEST.get('vapid:v3', 'json');
  assert.equal(next.pub, first.pub);
  assert.notEqual(after.jwk_sealed, before.jwk_sealed);
  assert.deepEqual((await vapid({ ZEST, SESSION_SECRET: current })).jwk, first.jwk);
});

test('/admin/notify: sent / gone (deleted) / failed (kept) are counted', async (tt) => {
  const env = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW };
  const ctx = { waitUntil() {} };
  const call = (path, o = {}) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method: o.method || 'GET', headers: { ...(o.auth ? { Authorization: 'Bearer ' + o.auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': '9.9.9.9', ...(o.body ? { 'Content-Type': 'application/json' } : {}) },
    body: o.body ? JSON.stringify(o.body) : undefined }), env, ctx);
  const tok = (await (await call('/admin/session', { method: 'POST', auth: PW })).json()).token;
  await env.ZEST.put('sub:ok', JSON.stringify({ endpoint: 'https://fcm.googleapis.com/ok' }));
  await env.ZEST.put('sub:dead', JSON.stringify({ endpoint: 'https://fcm.googleapis.com/dead' }));
  await env.ZEST.put('sub:flaky', JSON.stringify({ endpoint: 'https://fcm.googleapis.com/flaky' }));
  tt.mock.method(globalThis, 'fetch', async (url) => {
    const u = String(url);
    return new Response(null, { status: u.endsWith('/ok') ? 201 : u.endsWith('/dead') ? 410 : 503 });
  });
  const r = await (await call('/admin/notify', { method: 'POST', auth: tok, body: { topic: 'rel' } })).json();
  assert.equal(r.sent, 1); assert.equal(r.gone, 1); assert.equal(r.failed, 1);
  assert.equal(await env.ZEST.get('sub:dead'), null, 'a 410 subscription is deleted');
  assert.ok(await env.ZEST.get('sub:flaky'), 'a temporary failure keeps the subscription');
});

// ---------- config warning ----------
test('configWarnings: ALLOW_RAW_AUTH is reported (privately, not on /health)', () => {
  const good = { ADMIN_PASSWORD: 'x'.repeat(20), SESSION_SECRET: 'y'.repeat(40) };
  assert.deepEqual(configWarnings(good), []);
  assert.ok(configWarnings({ ...good, ALLOW_RAW_AUTH: '1' }).some((w) => w.startsWith('ALLOW_RAW_AUTH')));
});

// ---------- translation cache ----------
test('translate cache: same text = one AI call, failures are not cached', async () => {
  let calls = 0, fail = true;
  const env = { ZEST: fakeKV(), AI: { run: async () => { calls++; if (fail) throw new Error('quota'); return { response: 'Hello world' }; } } };
  await assert.rejects(cachedTranslate(env, 'Hallo Welt'));
  assert.equal(env.ZEST.m.size, 0, 'a failure leaves nothing in the cache');
  fail = false; calls = 0;
  assert.equal(await cachedTranslate(env, 'Hallo Welt'), 'Hello world');
  assert.equal(await cachedTranslate(env, 'Hallo Welt'), 'Hello world');
  assert.equal(calls, 1);
  await cachedTranslate(env, 'Another text');
  assert.equal(calls, 2);
  const [k, v] = [...env.ZEST.m.entries()][0];
  assert.match(k, /^trc:[0-9a-f]{32}$/);
  assert.equal(v.ttl, 604800);
});

function fakeR2() {
  const o = new Map();
  return { o, async head(k) { return o.has(k) ? {} : null; }, async put(k, v) { o.set(k, v); }, async list() { return { objects: [...o.keys()].map((key) => ({ key })), truncated: false }; }, async delete() {} };
}
test('the backup skips the translation cache', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('rel:1', 'a'); await ZEST.put('trc:abc', 'cached');
  const r = await backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, new Date('2026-12-03T10:00:00Z'));
  assert.equal(r.keys, 1);
});

// ---------- AI chat: optional per-person daily cap ----------
test('AI chat daily cap: off by default, counts per person per day, tells once, refunds', () => {
  CH_USER_DAY.clear();
  for (let i = 0; i < 50; i++) assert.equal(userDayCheck('u1', '2026-12-03', NaN), 'ok');
  assert.equal(userDayCheck('u2', '2026-12-03', 2), 'ok');
  assert.equal(userDayCheck('u2', '2026-12-03', 2), 'ok');
  assert.equal(userDayCheck('u2', '2026-12-03', 2), 'first');
  assert.equal(userDayCheck('u2', '2026-12-03', 2), 'blocked');
  assert.equal(userDayCheck('u3', '2026-12-03', 2), 'ok', 'another person is not affected');
  assert.equal(userDayCheck('u2', '2026-12-04', 2), 'ok', 'a new day starts again');
  userDayRefund('u2');
  assert.equal(userDayCheck('u2', '2026-12-04', 2), 'ok');
});

// ---------- manual cache purge ----------
test('POST /admin/cache/purge needs a session', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW };
  const pending = [];
  const ctx = { waitUntil: (p) => pending.push(p) };
  const call = (path, o = {}) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method: o.method || 'GET', headers: { ...(o.auth ? { Authorization: 'Bearer ' + o.auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': '9.9.9.9', ...(o.body ? { 'Content-Type': 'application/json' } : {}) } }), env, ctx);
  assert.equal((await call('/admin/cache/purge', { method: 'POST' })).status, 401);
  assert.equal((await call('/admin/cache/purge', { method: 'POST', auth: 'zs_' + 'A'.repeat(32) })).status, 401);
  const tok = (await (await call('/admin/session', { method: 'POST', auth: PW })).json()).token;
  const r = await call('/admin/cache/purge', { method: 'POST', auth: tok });
  assert.equal(r.status, 200);
  assert.deepEqual(await r.json(), { ok: true });
  await Promise.all(pending);
  assert.ok((await (await call('/admin/audit', { auth: tok })).json()).some((e) => e.p === '/admin/cache/purge'), 'the purge is in the audit log');
});

// ---------- bot language files ----------
test('bot languages: every language file has every key and the same {placeholders}', async () => {
  const files = readdirSync(new URL('../zestest/parts/bot/lang/', import.meta.url)).filter((f) => f.endsWith('.js')).map((f) => f.slice(0, -3)).sort();
  assert.deepEqual(files, [...LANGS].sort());
  const ph = (s) => [...s.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort().join(',');
  const mods = Object.fromEntries(await Promise.all(LANGS.map(async (l) => [l, (await import(`../zestest/parts/bot/lang/${l}.js`)).default])));
  const keys = Object.keys(mods.ar);
  assert.ok(keys.length > 150);
  for (const l of LANGS) {
    assert.deepEqual(keys.filter((k) => !(k in mods[l])), [], l + ': keys missing');
    assert.deepEqual(Object.keys(mods[l]).filter((k) => !(k in mods.ar)), [], l + ': unknown keys');
    for (const k of keys) {
      assert.ok(typeof mods[l][k] === 'string' && mods[l][k].trim(), `${l}.${k} is empty`);
      assert.equal(ph(mods[l][k]), ph(mods.ar[k]), `${l}.${k}: placeholders differ`);
    }
  }
  assert.equal(t('en', 'home'), 'Menu');
  assert.equal(t('xx', 'home'), mods.ar.home, 'unknown language falls back to Arabic');
  assert.equal(t('en', 'no_such_key'), 'no_such_key');
});

// ---------- restore tool as the real command ----------
test('tools/restore-backup.mjs: a real backup file is restored from the command line', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2(), KEY = 'k'.repeat(32);
  await ZEST.put('rel:1', '{"name":"v1"}'); await ZEST.put('sug:1', 'hello');
  await backupToR2({ ZEST, BACKUP, BACKUP_KEY: KEY }, new Date('2026-12-03T10:00:00Z'));
  const dir = mkdtempSync(join(tmpdir(), 'zest-'));
  const file = join(dir, 'backup.json');
  writeFileSync(file, BACKUP.o.get('backup/zest-2026-12-03.json'));
  const tool = new URL('../tools/restore-backup.mjs', import.meta.url).pathname;
  const run = (args, key) => spawnSync(process.execPath, [tool, ...args], { env: { ...process.env, BACKUP_KEY: key }, encoding: 'utf8' });
  const ok = run([file], KEY);
  assert.equal(ok.status, 0, ok.stderr);
  assert.deepEqual(JSON.parse(ok.stdout).sort((a, b) => a.key.localeCompare(b.key)), [{ key: 'rel:1', value: '{"name":"v1"}' }, { key: 'sug:1', value: 'hello' }]);
  const list = run([file, '--list'], KEY);
  assert.deepEqual(list.stdout.trim().split('\n').sort(), ['rel:1', 'sug:1']);
  const bad = run([file], 'wrong-key');
  assert.equal(bad.status, 1);
  assert.match(bad.stderr, /restore failed/);
});
