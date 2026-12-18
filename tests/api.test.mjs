import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = (extra = {}) => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW, ...extra });
const ctx = { waitUntil() {} };
let ipN = 0;
const call = (env, path, { method = 'GET', auth, body, ip, reauth, headers = {} } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method, redirect: 'manual',
    headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), ...(reauth ? { 'X-Reauth': reauth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': ip || '10.0.0.' + (++ipN), ...(body ? { 'Content-Type': 'application/json' } : {}), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
const owner = async (env) => (await (await call(env, '/admin/session', { method: 'POST', auth: PW, ip: '1.1.1.1' })).json()).token;
const REL = { name: 'ProjectZesT 1.0', info: 'Android 15', url: 'https://example.com/zest.zip', changelog: '- first' };
const SUM = 'a'.repeat(64);

test('releases: create, list publicly, edit, delete (with a SHA-256)', async () => {
  const env = mk(), t = await owner(env);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, name: '' } })).status, 400);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, url: 'http://x.test/a' } })).status, 400);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, sha256: 'xyz' } })).status, 400);
  const r = await (await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, sha256: SUM.toUpperCase() } })).json();
  assert.equal(r.sha256, SUM, 'stored lower-case');
  const list = await (await call(env, '/roms')).json();
  assert.equal(list.length, 1);
  assert.equal(list[0].sha256, SUM);
  assert.match(list[0].url, /\/dl\//, 'the public list only shows the counted redirect');
  assert.equal((await call(env, '/admin/releases/' + r.id, { method: 'PUT', auth: t, body: { ...REL, name: 'v1.1', sha256: '' } })).status, 200);
  assert.equal((await (await call(env, '/admin/releases', { auth: t })).json()).releases[0].sha256, '');
  assert.equal((await call(env, '/admin/releases/' + r.id, { method: 'DELETE', auth: t })).status, 200, 'deleting a release does not ask for the password again');
  assert.equal((await (await call(env, '/roms')).json()).length, 0);
});

test('an admin change shows up on /roms at once (the public cache is cleared)', async () => {
  const env = mk(), t = await owner(env);
  assert.equal((await (await call(env, '/roms')).json()).length, 0);
  await call(env, '/admin/releases', { method: 'POST', auth: t, body: REL });
  assert.equal((await (await call(env, '/roms')).json()).length, 1);
});

test('release API rejects mass-assignment fields and validates field types', async () => {
  const env = mk(), t = await owner(env);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, id: 'attacker', dl: 999 } })).status, 400);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, name: 42 } })).status, 400);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, size: '999' } })).status, 400);
});

test('release creation supports idempotency keys and rejects key reuse with a different payload', async () => {
  const env = mk(), t = await owner(env), key = 'release-create-test-key-0001';
  const headers = { 'Idempotency-Key': key };
  const first = await call(env, '/admin/releases', { method: 'POST', auth: t, body: REL, headers });
  assert.equal(first.status, 200);
  const a = await first.json();
  const replay = await call(env, '/admin/releases', { method: 'POST', auth: t, body: REL, headers });
  assert.equal(replay.status, 200);
  assert.equal(replay.headers.get('Idempotency-Replayed'), 'true');
  assert.equal((await replay.json()).id, a.id);
  const conflict = await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, name: 'different' }, headers });
  assert.equal(conflict.status, 409);
  assert.equal((await (await call(env, '/admin/releases', { auth: t })).json()).releases.length, 1);
});

test('notification endpoint rejects unknown fields and invalid cursor/topic types', async () => {
  const env = mk(), t = await owner(env);
  assert.equal((await call(env, '/admin/notify', { method: 'POST', auth: t, body: { topic: 'all' } })).status, 400);
  assert.equal((await call(env, '/admin/notify', { method: 'POST', auth: t, body: { cursor: 12 } })).status, 400);
  assert.equal((await call(env, '/admin/notify', { method: 'POST', auth: t, body: { cursor: 'x', isAdmin: true } })).status, 400);
});

test('admin release and suggestion lists support bounded pagination without breaking legacy list responses', async () => {
  const env = mk(), t = await owner(env);
  for (let i = 0; i < 3; i++) await call(env, '/admin/releases', { method: 'POST', auth: t, body: { ...REL, name: 'release ' + i } });
  const page1 = await (await call(env, '/admin/releases?limit=2&offset=0', { auth: t })).json();
  const page2 = await (await call(env, '/admin/releases?limit=2&offset=' + page1.next_offset, { auth: t })).json();
  assert.equal(page1.releases.length, 2);
  assert.equal(page1.total, 3);
  assert.equal(page2.releases.length, 1);
  assert.equal((await (await call(env, '/admin/releases?limit=500', { auth: t })).json()).error, 'limit must be between 1 and 100');
  for (let i = 0; i < 3; i++) await env.ZEST.put('sug:' + String(9999999999999 - Date.now() - i).padStart(13, '0') + 'abcde' + i, JSON.stringify({ text: 'idea ' + i }));
  const sug1 = await (await call(env, '/admin/suggestions?limit=2', { auth: t })).json();
  assert.equal(sug1.items.length, 2);
  assert.ok(sug1.next_cursor);
  const sug2 = await (await call(env, '/admin/suggestions?limit=2&cursor=' + encodeURIComponent(sug1.next_cursor), { auth: t })).json();
  assert.equal(sug2.items.length, 1);
  assert.equal(Array.isArray(await (await call(env, '/admin/suggestions', { auth: t })).json()), true);
});

test('download link redirects, and counts once per IP per release', async () => {
  const env = mk(), t = await owner(env);
  const r = await (await call(env, '/admin/releases', { method: 'POST', auth: t, body: REL })).json();
  for (const ip of ['2.2.2.2', '2.2.2.2', '2.2.2.2', '3.3.3.3']) {
    const res = await call(env, '/dl/' + r.id, { ip });
    assert.equal(res.status, 302);
    assert.equal(res.headers.get('Location'), REL.url);
  }
  assert.equal((await call(env, '/dl/nope')).status, 404);
  const rel = (await (await call(env, '/admin/releases', { auth: t })).json()).releases[0];
  assert.equal(rel.dl, 2);
});

test('suggestions: honeypot, too short, one per minute per IP, listed for the admin', async () => {
  const env = mk(), t = await owner(env);
  const post = (body, ip) => call(env, '/', { method: 'POST', body, ip });
  assert.equal((await post({ text: 'hi' })).status, 400);
  assert.equal((await post({ text: 'spam spam spam', website: 'x' })).status, 200);
  assert.equal((await (await call(env, '/admin/suggestions', { auth: t })).json()).length, 0, 'the honeypot stored nothing');
  assert.equal((await post({ text: 'please add dark mode', name: 'Ali' }, '4.4.4.4')).status, 200);
  assert.equal((await post({ text: 'and a second one', name: 'Ali' }, '4.4.4.4')).status, 429);
  const s = await (await call(env, '/admin/suggestions', { auth: t })).json();
  assert.equal(s.length, 1);
  assert.equal(s[0].name, 'Ali');
  assert.equal((await call(env, '/admin/suggestions/' + encodeURIComponent(s[0].key), { method: 'DELETE', auth: t })).status, 200);
});

test('suggestions: the global cap is 60 an hour', async () => {
  const env = mk();
  let busy = 0;
  for (let i = 0; i < 63; i++) if ((await call(env, '/', { method: 'POST', body: { text: 'suggestion number ' + i } })).status === 429) busy++;
  assert.equal(busy, 3);
});

const SUB = (n, extra = {}) => ({ endpoint: 'https://fcm.googleapis.com/fcm/send/' + n, keys: { p256dh: 'k'.repeat(87), auth: 'a'.repeat(22) }, ...extra });

test('push subscriptions: only real push services, shape checked, language and topics kept', async () => {
  const env = mk();
  const sub = (b, ip) => call(env, '/push/sub', { method: 'POST', body: b, ip });
  assert.equal((await sub({ endpoint: 'https://evil.example/x', keys: SUB(1).keys })).status, 400);
  assert.equal((await sub({ endpoint: SUB(1).endpoint })).status, 400);
  assert.equal((await sub(SUB(1, { lang: 'ar', topics: ['rel', 'bogus'] }))).status, 200);
  const rec = JSON.parse([...env.ZEST.m.entries()].find(([k]) => k.startsWith('sub:'))[1].value);
  assert.equal(rec.lang, 'ar');
  assert.deepEqual(rec.topics, ['rel']);
  assert.equal((await sub(SUB(1))).status, 200);
  const again = JSON.parse([...env.ZEST.m.entries()].find(([k]) => k.startsWith('sub:'))[1].value);
  assert.equal(again.lang, 'ar', 're-subscribing without a language keeps the old one');
  assert.equal((await call(env, '/push/unsub', { method: 'POST', body: { endpoint: SUB(1).endpoint } })).status, 200);
  assert.equal([...env.ZEST.m.keys()].filter((k) => k.startsWith('sub:')).length, 0);
});

test('push subscriptions: 5 new ones per IP per hour', async () => {
  const env = mk();
  const out = [];
  for (let i = 0; i < 7; i++) out.push((await call(env, '/push/sub', { method: 'POST', body: SUB(100 + i), ip: '8.8.8.8' })).status);
  assert.deepEqual(out, [200, 200, 200, 200, 200, 429, 429]);
});

test('notify: people who turned a topic off are skipped', async (t) => {
  const env = mk(), tok = await owner(env);
  await call(env, '/push/sub', { method: 'POST', body: SUB(1, { topics: ['rel'] }) });
  await call(env, '/push/sub', { method: 'POST', body: SUB(2, { topics: ['news'] }) });
  await call(env, '/push/sub', { method: 'POST', body: SUB(3) });
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 201 }));
  const rel = await (await call(env, '/admin/notify', { method: 'POST', auth: tok, body: {} })).json();
  assert.equal(rel.sent, 2, 'rel: #1 and #3');
  const news = await (await call(env, '/admin/notify', { method: 'POST', auth: tok, body: { topic: 'news' } })).json();
  assert.equal(news.sent, 2, 'news: #2 and #3');
});

test('/health: ok on a fresh Worker, 503 when the hourly cron went quiet', async () => {
  const env = mk();
  assert.equal((await call(env, '/health')).status, 200);
  await env.ZEST.put('health:cron', String(Date.now() - 10 * 60e3));
  const ok = await (await call(env, '/health')).json();
  assert.equal(ok.ok, true);
  assert.equal(ok.cron_age_min, 10);
  await env.ZEST.put('health:cron', String(Date.now() - 5 * 3600e3));
  const bad = await call(env, '/health');
  assert.equal(bad.status, 503);
  assert.equal((await bad.json()).ok, false);
  assert.ok(!JSON.stringify(await (await call(env, '/health')).json()).includes('pw'), 'no secrets');
});

test('the hourly cron records a heartbeat and the backup result', async () => {
  const env = mk({ BACKUP_KEY: 'b'.repeat(40), BACKUP: { head: async () => null, put: async () => {}, list: async () => ({ objects: [], truncated: false }), delete: async () => {} } });
  await worker.scheduled({}, env, { waitUntil: (p) => p });
  await new Promise((r) => setTimeout(r, 50));
  assert.ok(await env.ZEST.get('health:cron'));
  assert.equal((await env.ZEST.get('health:backup', 'json')).ok, true);
});

test('unknown routes are 404 and never leak a stack trace', async () => {
  const env = mk();
  const r = await call(env, '/nothing-here');
  assert.equal(r.status, 404);
  assert.deepEqual(await r.json(), { error: 'not found' });
});

test('guard: oversized bodies get 413, non-JSON bodies get 415, and every response carries X-Request-Id', async () => {
  const env = mk();
  const raw = (headers, body) => worker.fetch(new Request('https://zestest.velytz.workers.dev/', { method: 'POST', headers: { Origin: ORIGIN, 'CF-Connecting-IP': '4.4.4.' + (++ipN % 200), ...headers }, body }), env, ctx);
  const big = JSON.stringify({ text: 'x'.repeat(200 * 1024) });
  const r1 = await raw({ 'Content-Type': 'application/json' }, big);
  assert.equal(r1.status, 413);
  assert.match(r1.headers.get('X-Request-Id') || '', /^[0-9a-f]{8}$/);
  assert.equal((await raw({ 'Content-Type': 'text/plain' }, '{"text":"hello there"}')).status, 415);
  assert.equal((await raw({ 'Content-Type': 'application/json; charset=utf-8' }, '{"text":"hello there"}')).status, 200);
});

test('suggestions: HTML tags are stripped before storing', async () => {
  const env = mk(), t = await owner(env);
  const res = await call(env, '/', { method: 'POST', body: { name: '<b>Sam</b>', text: 'nice <script>alert(1)</script>rom, 2 < 3 and 5 > 4' } });
  assert.equal(res.status, 200);
  const list = (await (await call(env, '/admin/suggestions', { auth: t })).json());
  const s = (list.suggestions || list)[0];
  assert.equal(s.name, 'Sam');
  assert.ok(!/<script|<b>/.test(s.text), s.text);
  assert.ok(s.text.includes('2 < 3 and 5 > 4'), 'plain < and > in normal text survive');
});

test('SESSION_SECRET rotation: old sessions and the 2FA secret keep working while SESSION_SECRET_PREV holds the old key', async () => {
  const env = mk({ SESSION_SECRET: 'old-secret-0123456789-0123456789-0123' });
  const login = (e) => call(e, '/admin/session', { method: 'POST', auth: PW, ip: '5.5.5.5' });
  const tok = (await (await login(env)).json()).token;
  assert.equal((await call(env, '/admin/releases', { auth: tok })).status, 200);
  const rotated = { ...env, SESSION_SECRET: 'new-secret-0123456789-0123456789-0123' };
  assert.equal((await call(rotated, '/admin/releases', { auth: tok })).status, 401, 'without the PREV key the old session ends');
  const both = { ...rotated, SESSION_SECRET_PREV: 'old-secret-0123456789-0123456789-0123' };
  assert.equal((await call(both, '/admin/releases', { auth: tok })).status, 200, 'with the PREV key it carries on');
});
