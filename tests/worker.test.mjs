import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev';
const mk = () => ({ ZEST: fakeKV(), ADMIN_PASSWORD: 'pw-for-tests' });
const ctx = { waitUntil() {} };
const call = (env, path, { method = 'GET', auth, origin = ORIGIN, reauth } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method, headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), ...(reauth ? { 'X-Reauth': reauth } : {}), ...(origin ? { Origin: origin } : {}), 'CF-Connecting-IP': '9.9.9.9' },
  }), env, ctx);

test('wrong password is refused, right password gives a session token', async () => {
  const env = mk();
  assert.equal((await call(env, '/admin/session', { method: 'POST', auth: 'nope' })).status, 401);
  const r = await call(env, '/admin/session', { method: 'POST', auth: 'pw-for-tests' });
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.match(j.token, /^zs_/);
});

test('the token works on admin routes; after log-out it does not', async () => {
  const env = mk();
  const { token } = await (await call(env, '/admin/session', { method: 'POST', auth: 'pw-for-tests' })).json();
  assert.equal((await call(env, '/admin/releases', { auth: token })).status, 200);
  await call(env, '/admin/session', { method: 'DELETE', auth: token });
  assert.equal((await call(env, '/admin/releases', { auth: token })).status, 401);
});

test('log out everywhere needs the owner session and kills the others', async () => {
  const env = mk();
  const login = async () => (await (await call(env, '/admin/session', { method: 'POST', auth: 'pw-for-tests' })).json()).token;
  const a = await login(), b = await login();
  assert.equal((await call(env, '/admin/session/revoke-all', { method: 'POST' })).status, 401);
  // a valid session is not enough: the password has to be typed again
  assert.equal((await call(env, '/admin/session/revoke-all', { method: 'POST', auth: a })).status, 428);
  assert.equal((await call(env, '/admin/session/revoke-all', { method: 'POST', auth: a, reauth: 'wrong' })).status, 428);
  const r = await call(env, '/admin/session/revoke-all', { method: 'POST', auth: a, reauth: 'pw-for-tests' });
  assert.equal(r.status, 200);
  assert.equal((await call(env, '/admin/releases', { auth: b })).status, 401);
});

test('a raw session-looking string that was never issued is refused', async () => {
  const env = mk();
  assert.equal((await call(env, '/admin/releases', { auth: 'zs_' + 'A'.repeat(32) })).status, 401);
});

test('CORS preflight allows the X-Reauth header, so the admin panel can delete a release', async () => {
  const env = mk();
  const r = await worker.fetch(new Request('https://zestest.velytz.workers.dev/admin/releases/abc', {
    method: 'OPTIONS',
    headers: { Origin: ORIGIN, 'Access-Control-Request-Method': 'DELETE', 'Access-Control-Request-Headers': 'authorization,content-type,x-reauth', 'CF-Connecting-IP': '9.9.9.9' },
  }), env, ctx);
  assert.equal(r.status, 204);
  assert.equal(r.headers.get('Access-Control-Allow-Origin'), ORIGIN);
  assert.match(r.headers.get('Access-Control-Allow-Methods'), /DELETE/);
  assert.match(r.headers.get('Access-Control-Allow-Headers'), /X-Reauth/i);
});

test('CORS: allowed origin is echoed, others get no header, never "*"', async () => {
  const env = mk();
  const ok = await call(env, '/roms');
  assert.equal(ok.headers.get('Access-Control-Allow-Origin'), ORIGIN);
  const bad = await call(env, '/roms', { origin: 'https://evil.example' });
  assert.equal(bad.headers.get('Access-Control-Allow-Origin'), null);
  const none = await call(env, '/roms', { origin: null });
  assert.equal(none.headers.get('Access-Control-Allow-Origin'), null);
});

test('public GETs tell shared caches they may keep the answer for 30 s', async () => {
  const env = mk();
  const r = await call(env, '/roms');
  assert.equal(r.status, 200);
  assert.equal(r.headers.get('Cache-Control'), 'public, max-age=0, s-maxage=30, stale-while-revalidate=60, stale-if-error=86400');
});
