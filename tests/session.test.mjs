import test from 'node:test';
import assert from 'node:assert/strict';
import { mintSession, openSession, revokeSession, revokeAll, SESSION_LIMITS } from '../zestest/session.js';
import { fakeKV } from './fake-kv.mjs';

const env = () => ({ ZEST: fakeKV(), ADMIN_PASSWORD: 'correct horse battery staple' });
const { IDLE_MS, MAX_MS } = SESSION_LIMITS;

test('a minted token opens and returns the credential', async () => {
  const e = env();
  const t = await mintSession(e, 'pw1');
  assert.match(t, /^zs_[A-Za-z0-9_-]{32}$/);
  assert.equal(await openSession(e, t), 'pw1');
});

test('the password never appears in KV, and the raw token is not the KV key', async () => {
  const e = env();
  const t = await mintSession(e, 'super-secret-credential');
  const dump = JSON.stringify([...e.ZEST.m.entries()]);
  assert.ok(!dump.includes('super-secret-credential'));
  assert.ok(!dump.includes(t));
});

test('unknown, malformed and tampered tokens are rejected', async () => {
  const e = env();
  const t = await mintSession(e, 'pw');
  assert.equal(await openSession(e, 'zs_' + 'A'.repeat(32)), null);
  assert.equal(await openSession(e, 'garbage'), null);
  assert.equal(await openSession(e, ''), null);
  assert.equal(await openSession(e, t.slice(0, -1) + (t.endsWith('A') ? 'B' : 'A')), null);
});

test('idle timeout', async () => {
  const e = env(), t0 = 1_000_000;
  const t = await mintSession(e, 'pw', t0);
  assert.equal(await openSession(e, t, t0 + IDLE_MS - 1000), 'pw');
  assert.equal(await openSession(e, t, t0 + IDLE_MS - 1000 + IDLE_MS + 1), null);
});

test('sliding renewal can never pass the absolute limit', async () => {
  const e = env(), t0 = 1_000_000;
  const t = await mintSession(e, 'pw', t0);
  let now = t0, alive = true;
  while (now - t0 < MAX_MS + 3600e3) {        // keep it busy every 10 minutes for 9 hours
    now += 10 * 60e3;
    const c = await openSession(e, t, now);
    if (now - t0 >= MAX_MS) { assert.equal(c, null, 'must be dead after the absolute limit'); alive = false; break; }
    assert.equal(c, 'pw');
  }
  assert.equal(alive, false);
});

test('revoking one session leaves the others', async () => {
  const e = env();
  const a = await mintSession(e, 'pw'), b = await mintSession(e, 'pw');
  assert.equal(await revokeSession(e, a), true);
  assert.equal(await openSession(e, a), null);
  assert.equal(await openSession(e, b), 'pw');
});

test('revoke-all kills every session', async () => {
  const e = env();
  const ts = await Promise.all([1, 2, 3].map(() => mintSession(e, 'pw')));
  assert.equal(await revokeAll(e), 3);
  for (const t of ts) assert.equal(await openSession(e, t), null);
});

test('a different secret cannot open the session (e.g. after the password or SESSION_SECRET changes)', async () => {
  const e = env();
  const t = await mintSession(e, 'pw');
  assert.equal(await openSession({ ...e, ADMIN_PASSWORD: 'other' }, t), null);
  const e2 = { ...e, SESSION_SECRET: 'x'.repeat(32) };
  assert.equal(await openSession(e2, t), null);
});

test('session inventory exposes safe device metadata and supports revocation by session id', async () => {
  const { listSessions, revokeSessionById } = await import('../zestest/session.js');
  const e = env();
  const a = await mintSession(e, 'pw', Date.now(), { ua: 'Test Browser', cc: 'EG' });
  const b = await mintSession(e, 'pw', Date.now(), { ua: 'Second Browser', cc: 'US' });
  const rows = await listSessions(e, a);
  assert.equal(rows.length, 2);
  assert.equal(rows.find(x => x.current).device, 'Test Browser');
  assert.equal(rows.find(x => x.device === 'Test Browser').country, 'EG');
  assert.ok(rows.every(x => !('token' in x) && !('credential' in x) && !('key' in x)));
  const target = rows.find(x => x.device === 'Second Browser');
  assert.equal(await revokeSessionById(e, target.id), true);
  assert.equal(await openSession(e, b), null);
  assert.equal(await revokeSessionById(e, target.id), false);
});
