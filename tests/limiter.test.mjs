import test from 'node:test';
import assert from 'node:assert/strict';
import { rlHit, rlPeek, rlReset, rlClaim } from '../zestest/limiter.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

for (const [name, mk] of [['Durable Object', () => ({ ZEST: fakeKV(), RL: fakeRL() })], ['KV fallback', () => ({ ZEST: fakeKV() })]]) {
  test(`${name}: counts, limits, resets`, async () => {
    const env = mk();
    assert.equal(await rlPeek(env, 'k'), 0);
    assert.deepEqual(await rlHit(env, 'k', 60, 2), { count: 1, ok: true });
    assert.deepEqual(await rlHit(env, 'k', 60, 2), { count: 2, ok: true });
    assert.deepEqual(await rlHit(env, 'k', 60, 2), { count: 3, ok: false });
    assert.equal(await rlPeek(env, 'k'), 3);
    assert.equal((await rlHit(env, 'other', 60, 2)).count, 1, 'keys are independent');
    await rlReset(env, 'k');
    assert.equal(await rlPeek(env, 'k'), 0);
  });
}

test('Durable Object: parallel hits are counted exactly (no lost updates)', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL() };
  const rs = await Promise.all(Array.from({ length: 20 }, () => rlHit(env, 'race', 60, 5)));
  assert.equal(rs.filter((r) => r.ok).length, 5);
  assert.equal(await rlPeek(env, 'race'), 20);
});

test('Durable Object: a window that has ended starts again from zero', async (t) => {
  const env = { ZEST: fakeKV(), RL: fakeRL() };
  let now = 1_000_000;
  t.mock.method(Date, 'now', () => now);
  await rlHit(env, 'w', 60); await rlHit(env, 'w', 60);
  assert.equal(await rlPeek(env, 'w'), 2);
  now += 61_000;
  assert.equal(await rlPeek(env, 'w'), 0);
  assert.equal((await rlHit(env, 'w', 60)).count, 1);
});

for (const [name, mk] of [['Durable Object', () => ({ ZEST: fakeKV(), RL: fakeRL() })], ['KV fallback', () => ({ ZEST: fakeKV() })]]) {
  test(`${name}: claim accepts a value once and only higher values after it`, async () => {
    const env = mk();
    assert.deepEqual(await rlClaim(env, 'c', 100, 300), { ok: true });
    assert.deepEqual(await rlClaim(env, 'c', 100, 300), { ok: false }, 'same value again');
    assert.deepEqual(await rlClaim(env, 'c', 99, 300), { ok: false }, 'older value');
    assert.deepEqual(await rlClaim(env, 'c', 101, 300), { ok: true });
    assert.deepEqual(await rlClaim(env, 'other', 100, 300), { ok: true }, 'keys are independent');
  });
}

test('Durable Object: parallel claims of the same value, only one wins', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL() };
  const rs = await Promise.all(Array.from({ length: 10 }, () => rlClaim(env, 'race', 500, 300)));
  assert.equal(rs.filter((r) => r.ok).length, 1);
});

test('Durable Object: a claim and a counter on the same key do not disturb each other', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL() };
  await rlClaim(env, 'k', 7, 300);
  await rlHit(env, 'k', 60, 5);
  assert.equal(await rlPeek(env, 'k'), 1);
  assert.deepEqual(await rlClaim(env, 'k', 7, 300), { ok: false });
});

test('Durable Object: an expired claim can be taken again', async (t) => {
  const env = { ZEST: fakeKV(), RL: fakeRL() };
  let now = 2_000_000;
  t.mock.method(Date, 'now', () => now);
  assert.equal((await rlClaim(env, 'e', 5, 60)).ok, true);
  now += 61_000;
  assert.equal((await rlClaim(env, 'e', 5, 60)).ok, true);
});

test('rlIncr: permanent counter, seeded once, exact under parallel calls, survives the alarm', async () => {
  const { rlIncr } = await import('../zestest/limiter.js');
  const env = { RL: fakeRL() };
  const out = await Promise.all(Array.from({ length: 20 }, () => rlIncr(env, 'dlcnt:x', 5)));
  assert.deepEqual(out.sort((a, b) => a - b), Array.from({ length: 20 }, (_, i) => i + 6));
  const stub = env.RL.get(env.RL.idFromName('dlcnt:x'));
  await stub.fetch('https://rl/', { method: 'POST', body: JSON.stringify({ op: 'hit', ttl: 1 }) });
  await env.RL.objs.get('dlcnt:x').alarm();
  assert.equal(await rlIncr(env, 'dlcnt:x', 0), 26);
  assert.equal(await rlIncr({}, 'k', 7), 8, 'no binding: old behaviour');
});
