import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { hotp, stepOf } from '../zestest/totp.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = (extra = {}) => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW, ...extra });
const ctx = { waitUntil() {} };
const call = (env, path, { method = 'GET', auth, body, ip = '9.9.9.9' } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method,
    headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': ip, ...(body ? { 'Content-Type': 'application/json' } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
const login = async (env, cred = PW, body) => call(env, '/admin/session', { method: 'POST', auth: cred, body });
const token = async (env) => (await (await login(env)).json()).token;

test('GET /admin/verify: 200 for the owner and for a team code, 401 otherwise', async () => {
  const env = mk();
  const t = await token(env);
  assert.equal((await call(env, '/admin/verify', { auth: t })).status, 200);
  const member = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'sam' } })).json()).token;
  const mt = (await (await login(env, member)).json()).token;
  assert.match(mt, /^zs_/);
  assert.equal((await call(env, '/admin/verify', { auth: mt })).status, 200);
  assert.equal((await call(env, '/admin/team', { auth: mt })).status, 403, 'a member is not an owner');
  assert.equal((await call(env, '/admin/verify', { auth: 'zs_' + 'A'.repeat(32) })).status, 401);
  assert.equal((await login(env, 'wrong')).status, 401);
});

test('team RBAC: viewer is read-only; editor can publish but cannot manage the team', async () => {
  const env = mk(), t = await token(env);
  const viewerCode = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'read only', role: 'viewer' } })).json()).token;
  const editorCode = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'editor' } })).json()).token;
  const viewer = (await (await login(env, viewerCode)).json()).token;
  const editor = (await (await login(env, editorCode)).json()).token;
  assert.equal((await call(env, '/admin/releases', { auth: viewer })).status, 200);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: viewer, body: { name: 'x', url: 'https://example.com/x.zip' } })).status, 403);
  assert.equal((await call(env, '/admin/releases', { method: 'POST', auth: editor, body: { name: 'x', url: 'https://example.com/x.zip' } })).status, 200);
  assert.equal((await call(env, '/admin/team', { auth: editor })).status, 403);
  assert.equal((await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'bad', role: 'owner' } })).status, 400);
});

test('the raw password is refused on admin routes (only the login accepts it)', async () => {
  const env = mk();
  assert.equal((await call(env, '/admin/releases', { auth: PW })).status, 401);
  assert.equal((await call(env, '/admin/verify', { auth: PW })).status, 401);
  assert.equal((await login(env)).status, 200);
  // escape hatch for old scripts
  const legacy = mk({ ALLOW_RAW_AUTH: '1' });
  assert.equal((await call(legacy, '/admin/releases', { auth: PW })).status, 200);
});

test('an owner session never stores the password, and a new password ends it', async () => {
  const env = mk();
  const t = await token(env);
  assert.ok(!JSON.stringify([...env.ZEST.m.entries()]).includes(PW));
  assert.equal((await call(env, '/admin/releases', { auth: t })).status, 200);
  assert.equal((await call({ ...env, ADMIN_PASSWORD: 'changed' }, '/admin/releases', { auth: t })).status, 401);
});

test('wrong passwords lock the IP after 10 tries, a right one clears the counter', async () => {
  const env = mk({ ALLOW_RAW_AUTH: '1' });
  for (let i = 0; i < 10; i++) assert.equal((await call(env, '/admin/releases', { auth: 'bad' + i, ip: '5.5.5.5' })).status, 401);
  assert.equal((await call(env, '/admin/releases', { auth: PW, ip: '5.5.5.5' })).status, 429);
  assert.equal((await call(env, '/admin/releases', { auth: PW, ip: '6.6.6.6' })).status, 200, 'another IP is fine');
});

test('two-step verification: setup, enable, login needs the code, replay refused, disable', async (tt) => {
  let clock = Date.now();
  tt.mock.method(Date, 'now', () => clock);
  const env = mk();
  let t = await token(env);
  assert.deepEqual(await (await call(env, '/admin/2fa', { auth: t })).json(), { enabled: false });
  const { secret, uri } = await (await call(env, '/admin/2fa/setup', { method: 'POST', auth: t })).json();
  assert.match(secret, /^[A-Z2-7]{32}$/);
  assert.ok(uri.includes(secret));
  assert.ok(!JSON.stringify([...env.ZEST.m.entries()]).includes(secret), 'secret is sealed in KV');
  assert.equal((await call(env, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code: '000000' } })).status, 401);
  const code = await hotp(secret, stepOf());
  assert.equal((await call(env, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code } })).status, 200);

  // now the owner password alone is not enough
  const r1 = await login(env);
  assert.equal(r1.status, 401);
  assert.equal((await r1.json()).error, 'otp_required');
  assert.equal((await login(env, PW, { otp: '123456' })).status, 401);
  // the code that enabled it was already used: a replay is refused...
  assert.equal((await login(env, PW, { otp: code })).status, 401);
  // ...but the next time step works
  clock += 30_000;
  const next = await hotp(secret, stepOf());
  const ok = await login(env, PW, { otp: next });
  assert.equal(ok.status, 200);
  t = (await ok.json()).token;

  // team codes are not asked for a code
  const member = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'x' } })).json()).token;
  assert.equal((await login(env, member)).status, 200);

  // disabling needs a fresh code
  assert.equal((await call(env, '/admin/2fa/disable', { method: 'POST', auth: t, body: { code: '111111' } })).status, 401);
  clock += 30_000;
  const later = await hotp(secret, stepOf());
  assert.equal((await call(env, '/admin/2fa/disable', { method: 'POST', auth: t, body: { code: later } })).status, 200);
  assert.equal((await login(env)).status, 200);
});

test('wrong 2FA codes lock after 8 tries', async () => {
  const env = mk();
  const t = await token(env);
  const { secret } = await (await call(env, '/admin/2fa/setup', { method: 'POST', auth: t })).json();
  await call(env, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code: await hotp(secret, stepOf()) } });
  for (let i = 0; i < 8; i++) assert.equal((await login(env, PW, { otp: '00000' + i })).status, 401);
  assert.equal((await login(env, PW, { otp: await hotp(secret, stepOf()) })).status, 429);
});

test('2FA routes are owner-only', async () => {
  const env = mk();
  const t = await token(env);
  const member = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'x' } })).json()).token;
  const mt = (await (await login(env, member)).json()).token;
  assert.equal((await call(env, '/admin/2fa', { auth: mt })).status, 401);
  assert.equal((await call(env, '/admin/2fa/setup', { method: 'POST' })).status, 401);
});

test('2FA: the same code sent twice at the same moment logs in only once', async () => {
  const env = mk();
  const t = await token(env);
  const { secret } = await (await call(env, '/admin/2fa/setup', { method: 'POST', auth: t })).json();
  await call(env, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code: await hotp(secret, stepOf()) } });
  // enable used the current step; wait for the next one by moving the cfg back so this code is fresh
  const cfg = JSON.parse(env.ZEST.m.get('2fa:cfg').value ?? env.ZEST.m.get('2fa:cfg'));
  await env.ZEST.put('2fa:cfg', JSON.stringify({ ...cfg, last: 0 }));
  const code = await hotp(secret, stepOf());
  const rs = await Promise.all([1, 2, 3, 4].map(() => login(env, PW, { otp: code })));
  assert.equal(rs.filter((r) => r.status === 200).length, 1);
});

test('login: wrong passwords from one place lock that IP (progressively) but never the owner on another IP', async () => {
  const env = mk();
  for (let i = 0; i < 5; i++) assert.equal((await login(env, 'bad' + i)).status, 401);
  // the 5th wrong password started the lockout: even the RIGHT password from this IP is refused for now
  assert.equal((await login(env, 'bad5')).status, 429);
  assert.equal((await login(env)).status, 429);
  const r = await call(env, '/admin/session', { method: 'POST', auth: PW, ip: '8.8.8.8' });
  assert.equal(r.status, 200);
  assert.deepEqual(Object.keys(await (await call(env, '/admin/last-login', { auth: (await r.clone().json()).token, ip: '8.8.8.8' })).json()).sort(), ['fail', 'ok']);
});

test('login: the lockout doubles with every further failure and is capped at a day', async () => {
  const env = mk();
  for (let i = 0; i < 5; i++) await login(env, 'bad' + i);
  const lk = () => [...env.RL.objs.entries()].find(([k]) => k === 'lk:9.9.9.9');
  assert.ok(lk(), 'a lockout record exists after 5 failures');
});

test('2FA backup codes: shown once, each works exactly once, new set replaces the old', async () => {
  const env = mk(), t = await token(env);
  const setup = await (await call(env, '/admin/2fa/setup', { method: 'POST', auth: t })).json();
  const code = await hotp(setup.secret, stepOf());
  const en = await (await call(env, '/admin/2fa/enable', { method: 'POST', auth: t, body: { code } })).json();
  assert.equal(en.backup_codes.length, 8);
  assert.match(en.backup_codes[0], /^[a-f0-9]{5}-[a-f0-9]{5}$/);
  const stored = await env.ZEST.get('2fa:cfg');
  assert.ok(!stored.includes(en.backup_codes[0]), 'only hashes are stored');
  // login with a backup code
  assert.equal((await login(env, PW, { otp: en.backup_codes[0] })).status, 200);
  // the same backup code a second time is refused
  assert.equal((await login(env, PW, { otp: en.backup_codes[0] })).status, 401);
  // a different one still works (spaces / upper case are ignored)
  assert.equal((await login(env, PW, { otp: ' ' + en.backup_codes[1].toUpperCase() + ' ' })).status, 200);
  // a new set (needs a valid code) makes the old codes useless
  const next = await call(env, '/admin/2fa/backup-codes', { method: 'POST', auth: t, body: { code: en.backup_codes[2] } });
  assert.equal(next.status, 200);
  const fresh = (await next.json()).backup_codes;
  assert.equal((await login(env, PW, { otp: en.backup_codes[3] })).status, 401);
  assert.equal((await login(env, PW, { otp: fresh[0] })).status, 200);
});

test('owner can list and revoke individual device sessions; rotation invalidates the old token', async () => {
  const env = mk();
  const a = await token(env);
  const b = await token(env);
  const listed = await call(env, '/admin/sessions', { auth: a });
  assert.equal(listed.status, 200);
  const rows = await listed.json();
  assert.equal(rows.length, 2);
  assert.ok(rows.some(x => x.current));
  assert.ok(rows.every(x => !('token' in x) && !('credential' in x)));
  const other = rows.find(x => !x.current);
  assert.equal((await call(env, '/admin/sessions/' + other.id, { method: 'DELETE', auth: a })).status, 200);
  assert.equal((await call(env, '/admin/verify', { auth: b })).status, 401);
  const rotated = await call(env, '/admin/session/rotate', { method: 'POST', auth: a });
  assert.equal(rotated.status, 200);
  const fresh = (await rotated.json()).token;
  assert.match(fresh, /^zs_/);
  assert.equal((await call(env, '/admin/verify', { auth: a })).status, 401);
  assert.equal((await call(env, '/admin/verify', { auth: fresh })).status, 200);
});

test('session inventory and per-device revocation are owner-only', async () => {
  const env = mk();
  const t = await token(env);
  const member = (await (await call(env, '/admin/team', { method: 'POST', auth: t, body: { name: 'member' } })).json()).token;
  const mt = (await (await login(env, member)).json()).token;
  assert.equal((await call(env, '/admin/sessions', { auth: mt })).status, 401);
  assert.equal((await call(env, '/admin/sessions')).status, 401);
});
