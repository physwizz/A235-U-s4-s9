import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import worker from '../zestest/index.js';
import { mintSession, openSession } from '../zestest/session.js';
import { hotp, stepOf } from '../zestest/totp.js';
import { auditPath, isAuditable } from '../zestest/admin-audit.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = (extra = {}) => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW, ...extra });
// collects waitUntil promises so a test can wait for background writes (the audit log)
const mkCtx = () => { const p = []; return { waitUntil: (x) => p.push(x), done: () => Promise.all(p) }; };
const call = (env, ctx, path, { method = 'GET', auth, body, ip = '9.9.9.9' } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method,
    headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': ip, ...(body ? { 'Content-Type': 'application/json' } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
const token = async (env, ctx) => (await (await call(env, ctx, '/admin/session', { method: 'POST', auth: PW })).json()).token;

// ---------- session cap ----------
test('the session cap ends the oldest sessions first', async () => {
  const env = { ZEST: fakeKV(), ADMIN_PASSWORD: PW, MAX_SESSIONS: '3' };
  const toks = [];
  for (let i = 0; i < 5; i++) toks.push(await mintSession(env, 'pw', 1_000_000 + i * 1000));
  const alive = [];
  for (const t of toks) alive.push((await openSession(env, t, 1_010_000)) !== null);
  assert.deepEqual(alive, [false, false, true, true, true]);
});

test('the default cap is 10 sessions', async () => {
  const env = { ZEST: fakeKV(), ADMIN_PASSWORD: PW };
  const toks = [];
  for (let i = 0; i < 12; i++) toks.push(await mintSession(env, 'pw', 2_000_000 + i * 1000));
  assert.equal(env.ZEST.m.size, 10);
  assert.equal(await openSession(env, toks[11], 2_020_000), 'pw');
});

// ---------- REQUIRE_2FA ----------
test('REQUIRE_2FA: the panel is closed until 2FA is on, then it opens', async (tt) => {
  let clock = Date.now();
  tt.mock.method(Date, 'now', () => clock);
  const env = mk({ REQUIRE_2FA: '1' }), ctx = mkCtx();
  const t = await token(env, ctx);
  assert.match(t, /^zs_/, 'the owner can still sign in');
  const blocked = await call(env, ctx, '/admin/releases', { auth: t });
  assert.equal(blocked.status, 403);
  assert.equal((await blocked.json()).error, '2fa_setup_required');
  assert.equal((await call(env, ctx, '/admin/2fa', { auth: t })).status, 200, '2FA routes stay reachable');
  const { secret } = await (await call(env, ctx, '/admin/2fa/setup', { method: 'POST', auth: t })).json();
  const code = await hotp(secret, stepOf());
  assert.equal((await call(env, ctx, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code } })).status, 200);
  assert.equal((await call(env, ctx, '/admin/releases', { auth: t })).status, 200, 'open once 2FA is enabled');
});

test('REQUIRE_2FA is off by default', async () => {
  const env = mk(), ctx = mkCtx();
  assert.equal((await call(env, ctx, '/admin/releases', { auth: await token(env, ctx) })).status, 200);
});

// ---------- admin audit log ----------
test('audit: successful admin changes are logged without ids, tokens or IPs; reads and failures are not', async () => {
  const env = mk(), ctx = mkCtx();
  const t = await token(env, ctx);
  await call(env, ctx, '/admin/releases', { auth: t });                                  // GET: not logged
  await call(env, ctx, '/admin/team', { method: 'POST', auth: t, body: { name: 'sam' } }); // logged
  await call(env, ctx, '/admin/team', { method: 'POST', auth: 'zs_' + 'A'.repeat(32), body: { name: 'x' } }); // 401: not logged
  await ctx.done();
  const res = await call(env, ctx, '/admin/audit', { auth: t });
  assert.equal(res.status, 200);
  const list = await res.json();
  assert.ok(list.some((e) => e.m === 'POST' && e.p === '/admin/team' && e.s === 200));
  assert.ok(!list.some((e) => e.m === 'GET'));
  assert.equal(list.filter((e) => e.p === '/admin/team').length, 1);
  const dump = JSON.stringify(list);
  assert.ok(!dump.includes(t) && !dump.includes('9.9.9.9') && !dump.includes(PW));
});

test('audit: the log needs an owner session', async () => {
  const env = mk(), ctx = mkCtx();
  assert.equal((await call(env, ctx, '/admin/audit')).status, 401);
  assert.equal((await call(env, ctx, '/admin/audit', { auth: 'zs_' + 'A'.repeat(32) })).status, 401);
});

test('audit helpers', () => {
  assert.equal(auditPath('/admin/releases/abc123'), '/admin/releases/:id');
  assert.equal(auditPath('/admin/team'), '/admin/team');
  assert.equal(auditPath('/admin/cache/purge'), '/admin/cache/purge');
  assert.equal(auditPath('/admin/team/lq3k9x2a1b'), '/admin/team/:id');
  assert.ok(isAuditable('DELETE', '/admin/releases/x', 200));
  assert.ok(!isAuditable('GET', '/admin/releases', 200));
  assert.ok(!isAuditable('POST', '/admin/session', 401));
  assert.ok(!isAuditable('POST', '/', 200));
});

// ---------- Turnstile (optional) ----------
test('Turnstile: off without a secret; with one the token is checked', async (tt) => {
  const post = (env, extra = {}, ip = '7.7.7.7') => call(env, mkCtx(), '/', { method: 'POST', ip, body: { text: 'a real suggestion', ...extra } });
  assert.equal((await post(mk())).status, 200, 'no secret: no check');

  const env = mk({ TURNSTILE_SECRET: 's3cret' });
  let verdict = true, asked = 0;
  tt.mock.method(globalThis, 'fetch', async (url, init) => {
    assert.equal(String(url), 'https://challenges.cloudflare.com/turnstile/v0/siteverify');
    asked++;
    assert.equal(init.body.get('secret'), 's3cret');
    return new Response(JSON.stringify({ success: verdict }));
  });
  assert.equal((await post(env, {}, '7.7.7.1')).status, 400, 'no token');
  assert.equal(asked, 0, 'no call to Cloudflare without a token');
  assert.equal((await post(env, { 'cf-turnstile-response': 'tok' }, '7.7.7.2')).status, 200);
  verdict = false;
  assert.equal((await post(env, { 'cf-turnstile-response': 'tok' }, '7.7.7.3')).status, 400, 'rejected token');
});

// ---------- innerHTML guard ----------
test('innerHTML: every use in the site scripts is on the reviewed list (static strings only)', () => {
  // Reviewed: none of these insert text that comes from the API or from a visitor. A NEW use must be reviewed, then added here.
  const reviewed = { 'fx.js': 2, 'hub.js': 2, 'install-extras.js': 2, 'suggest.js': 1, 'ui.js': 2, 'zest-studio.js': 4 }; // Studio templates escape all stored values before insertion.
  const found = {};
  for (const f of readdirSync(new URL('..', import.meta.url)).filter((x) => x.endsWith('.js'))) {
    const n = (readFileSync(new URL('../' + f, import.meta.url), 'utf8').match(/\.innerHTML\s*=/g) || []).length;
    if (n) found[f] = n;
  }
  assert.deepEqual(found, reviewed, 'a new innerHTML assignment appeared: use textContent / DOM methods, or review it and update this list');
});
