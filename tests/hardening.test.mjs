// GET /version, ETag / 304 on the public GETs, Retry-After on 429, and the chat socket's Origin check.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import worker from '../zestest/index.js';
import { withRetryAfter } from '../zestest/guard.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = (extra = {}) => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW, ...extra });
const ctx = { waitUntil() {} };
let ipN = 0;
const call = (env, path, { method = 'GET', auth, body, headers = {}, origin = ORIGIN } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method, redirect: 'manual',
    headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), ...(origin ? { Origin: origin } : {}), 'CF-Connecting-IP': '10.9.0.' + (++ipN), ...(body ? { 'Content-Type': 'application/json' } : {}), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
const owner = async (env) => (await (await call(env, '/admin/session', { method: 'POST', auth: PW })).json()).token;
const REL = { name: 'ProjectZesT 1.0', info: 'Android 15', url: 'https://example.com/zest.zip', changelog: '- first' };

// ---------- /version ----------
test('/version returns the build number, and it matches the ?v= of the site', async () => {
  const j = await (await call(mk(), '/version')).json();
  const site = /\?v=(\d+)/.exec(readFileSync(join(root, 'index.html'), 'utf8'))[1];
  assert.equal(j.worker, 'zestest');
  assert.equal(String(j.version), site, 'run: python3 tools/build.py --bump');
});

// ---------- ETag ----------
test('/roms: has an ETag, answers 304 to If-None-Match, and the tag changes when the data changes', async () => {
  const env = mk(), t = await owner(env);
  await call(env, '/admin/releases', { method: 'POST', auth: t, body: REL });
  const a = await call(env, '/roms'), tag = a.headers.get('ETag');
  assert.equal(a.status, 200);
  assert.match(tag, /^"[0-9a-f]{24}"$/);
  const again = await call(env, '/roms', { headers: { 'If-None-Match': tag } });
  assert.equal(again.status, 304);
  assert.equal(await again.text(), '', '304 has no body');
  assert.equal(again.headers.get('ETag'), tag);
  assert.equal((await call(env, '/roms', { headers: { 'If-None-Match': '"other"' } })).status, 200);
  assert.equal((await call(env, '/roms', { headers: { 'If-None-Match': 'W/' + tag } })).status, 304, 'weak validators match too');
  await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, name: 'ProjectZesT 2.0' } });
  const changed = await call(env, '/roms', { headers: { 'If-None-Match': tag } });
  assert.equal(changed.status, 200, 'new data -> full answer');
  assert.notEqual(changed.headers.get('ETag'), tag);
});

test('a 304 still carries the CORS header, so the browser accepts it', async () => {
  const env = mk(), tag = (await call(env, '/roms')).headers.get('ETag');
  const r = await call(env, '/roms', { headers: { 'If-None-Match': tag } });
  assert.equal(r.status, 304);
  assert.equal(r.headers.get('Access-Control-Allow-Origin'), ORIGIN);
});

// ---------- Retry-After ----------
test('a rate-limited login (429) says when to come back', async () => {
  const env = mk({ LOGIN_LIMITER: { limit: async () => ({ success: false }) } });
  const r = await call(env, '/admin/session', { method: 'POST', auth: PW });
  assert.equal(r.status, 429);
  assert.equal(r.headers.get('Retry-After'), '60');
});

test('withRetryAfter: adds 60 to a limiter 429, keeps an existing header, skips lockouts and other statuses', async () => {
  const j = (o, status, h = {}) => new Response(JSON.stringify(o), { status, headers: { 'Content-Type': 'application/json', ...h } });
  assert.equal((await withRetryAfter(j({ error: 'slow down' }, 429))).headers.get('Retry-After'), '60');
  assert.equal((await withRetryAfter(j({ error: 'slow down' }, 429, { 'Retry-After': '5' }))).headers.get('Retry-After'), '5');
  assert.equal((await withRetryAfter(j({ error: 'too many attempts' }, 429))).headers.get('Retry-After'), null, 'a lockout has an unknown length');
  assert.equal((await withRetryAfter(j({ error: 'x' }, 500))).headers.get('Retry-After'), null);
  const kept = await withRetryAfter(j({ error: 'slow down' }, 429));
  assert.deepEqual(await kept.json(), { error: 'slow down' }, 'the body survives');
});

// ---------- chat socket ----------
const ws = (env, { origin, upgrade = 'websocket' } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev/ws', { headers: { ...(origin ? { Origin: origin } : {}), ...(upgrade ? { Upgrade: upgrade } : {}) } }), env, ctx);

test('chat socket: no Origin, or an Origin that is not the site, is refused (403)', async () => {
  const env = mk();
  assert.equal((await ws(env)).status, 403, 'no Origin');
  assert.equal((await ws(env, { origin: 'https://evil.example' })).status, 403);
  assert.equal((await ws(env, { origin: ORIGIN + '.evil.example' })).status, 403, 'prefix tricks do not pass');
  assert.equal((await ws(env, { origin: 'null' })).status, 403);
});

test('chat socket: the real site Origin passes the check (then needs a WebSocket upgrade)', async () => {
  assert.equal((await ws(mk(), { origin: ORIGIN, upgrade: '' })).status, 426);
});

test('chat socket: a custom domain set in SITE_URL is allowed and the old one is not', async () => {
  const env = mk({ SITE_URL: 'https://zest.example' });
  assert.equal((await ws(env, { origin: 'https://zest.example', upgrade: '' })).status, 426);
  assert.equal((await ws(env, { origin: ORIGIN, upgrade: '' })).status, 403);
});

test('chat socket: the connection limiter answers 429 with Retry-After', async () => {
  const env = mk({ WS_LIMITER: { limit: async () => ({ success: false }) } });
  const r = await ws(env, { origin: ORIGIN });
  assert.equal(r.status, 429);
  assert.equal(r.headers.get('Retry-After'), '60');
});

// ---------- chat names ----------
import { chatPart } from '../zestest/parts/chat.js';

test('chat names: look-alike letters, accents and full-width letters cannot fake a reserved name', () => {
  const reserved = (n) => chatPart.RESERVED.includes(chatPart.norm(n));
  for (const n of ['admin', 'ADMIN', ' A d m i n ', 'аdmin', 'аdmіn', 'ａｄｍｉｎ', 'Àdmin', 'zеst', 'Zest!', 'Project-Zest', 'ѕupport', 'moderаtor'])
    assert.ok(reserved(n), n + ' must count as reserved');
});

test('chat names: normal names (Latin and Arabic) are not touched', () => {
  const reserved = (n) => chatPart.RESERVED.includes(chatPart.norm(n));
  for (const n of ['Ahmed', 'Sara99', 'أحمد', 'محمد علي', 'Моди', 'Zestful', 'administrator2'])
    assert.ok(!reserved(n), n + ' must be allowed');
  assert.equal(chatPart.norm('أحمد'), 'أحمد', 'Arabic letters are kept');
});
