import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { configWarnings, checkConfig } from '../zestest/monitor.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const GOOD = { SESSION_SECRET: 'x'.repeat(40), ADMIN_PASSWORD: 'a-long-password-123' };

test('configWarnings: a strong setup has no warnings', () => {
  assert.deepEqual(configWarnings(GOOD), []);
  assert.deepEqual(configWarnings({ ...GOOD, BACKUP: {}, BACKUP_KEY: 'k'.repeat(32) }), []);
});

test('configWarnings: reports a missing / short SESSION_SECRET, a short password and a missing BACKUP_KEY', () => {
  assert.match(configWarnings({ ADMIN_PASSWORD: GOOD.ADMIN_PASSWORD }).join(), /SESSION_SECRET/);
  assert.match(configWarnings({ ...GOOD, SESSION_SECRET: 'short' }).join(), /SESSION_SECRET/);
  assert.match(configWarnings({ ...GOOD, ADMIN_PASSWORD: 'pw' }).join(), /ADMIN_PASSWORD/);
  assert.match(configWarnings({ ...GOOD, BACKUP: {} }).join(), /BACKUP_KEY/);
  assert.match(configWarnings({ ...GOOD, BACKUP: {}, BACKUP_KEY: 'short' }).join(), /BACKUP_KEY/);
  // no R2 binding = backups are off, so a missing BACKUP_KEY is not a problem
  assert.deepEqual(configWarnings(GOOD), []);
});

test('checkConfig: returns the warnings and does not throw without Telegram', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: 'pw' };
  assert.equal((await checkConfig(env)).length, 2);
});

const login = (env) => worker.fetch(new Request('https://zestest.velytz.workers.dev/admin/session', {
  method: 'POST', headers: { Authorization: 'Bearer ' + env.ADMIN_PASSWORD, Origin: 'https://projectzest.velytz.workers.dev', 'CF-Connecting-IP': '1.1.1.1' },
}), env, { waitUntil() {} });

test('REQUIRE_SECRETS=1: login is blocked until SESSION_SECRET exists; without the flag nothing changes', async () => {
  const base = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: 'a-long-password-123' };
  assert.equal((await login({ ...base })).status, 200);
  const strict = await login({ ...base, REQUIRE_SECRETS: '1' });
  assert.equal(strict.status, 500);
  assert.equal((await strict.json()).error, 'SESSION_SECRET missing');
  assert.equal((await login({ ...base, REQUIRE_SECRETS: '1', SESSION_SECRET: 'x'.repeat(40) })).status, 200);
});
