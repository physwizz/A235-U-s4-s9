import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { integrationHealth } from '../zestest/integration-health.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev';
const PASSWORD = 'owner-test-password-123';
const ctx = { waitUntil() {} };
const call = (env, path, auth) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
  headers: { Origin: ORIGIN, ...(auth ? { Authorization: 'Bearer ' + auth } : {}) },
}), env, ctx);
const login = async (env) => (await (await worker.fetch(new Request('https://zestest.velytz.workers.dev/admin/session', {
  method: 'POST', headers: { Origin: ORIGIN, Authorization: 'Bearer ' + PASSWORD, 'CF-Connecting-IP': '9.9.9.9' },
}), env, ctx)).json()).token;

test('integration inventory reports configured services without leaking secrets', async () => {
  const env = {
    ZEST: fakeKV(), RL: fakeRL(), CHAT: {}, AI: {}, BACKUP: {},
    BACKUP_KEY: 'b'.repeat(40), TG_TOKEN: 'telegram-secret-must-not-leak',
    ADMIN_PASSWORD: PASSWORD, SESSION_SECRET: 's'.repeat(40), MAX_SESSIONS: '24',
  };
  await env.ZEST.put('vapid:v3', JSON.stringify({ pub: 'public-key', jwk_sealed: 'sealed-private-key' }));
  const report = await integrationHealth(env, 123456);
  assert.equal(report.version > 0, true);
  assert.equal(report.checkedAt, 123456);
  assert.equal(report.scaling.maxAdminSessions, 24);
  assert.equal(report.scaling.publicCachedRoutes, 4);
  assert.equal(report.scaling.boundedAdminPagination, true);
  assert.deepEqual(report.integrations.map(x => x.state), ['configured', 'configured', 'configured', 'configured', 'configured', 'configured', 'configured']);
  assert.equal(JSON.stringify(report).includes('telegram-secret-must-not-leak'), false);
  assert.equal(JSON.stringify(report).includes('sealed-private-key'), false);
});

test('integration inventory marks optional and degraded fallbacks accurately', async () => {
  const report = await integrationHealth({ ZEST: fakeKV() });
  const byId = Object.fromEntries(report.integrations.map(x => [x.id, x]));
  assert.equal(byId['rate-limit-do'].state, 'fallback');
  assert.equal(byId['r2-backup'].state, 'optional');
  assert.equal(byId['workers-ai'].state, 'optional');
  assert.equal(byId.telegram.state, 'optional');
  assert.equal(byId['web-push'].state, 'not-initialized');
});

test('integration inventory endpoint requires an authenticated owner session', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PASSWORD, SESSION_SECRET: 's'.repeat(40) };
  assert.equal((await call(env, '/admin/integrations')).status, 401);
  const token = await login(env);
  const response = await call(env, '/admin/integrations', token);
  assert.equal(response.status, 200);
  const report = await response.json();
  assert.equal(report.scaling.workerArchitecture, 'modular-single-worker');
  assert.ok(Array.isArray(report.integrations));
});

test('integration inventory endpoint never returns secret values', async () => {
  const env = { ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PASSWORD, SESSION_SECRET: 's'.repeat(40), TG_TOKEN: 'do-not-return-this-token' };
  const token = await login(env);
  const response = await call(env, '/admin/integrations', token);
  assert.equal(response.status, 200);
  assert.equal((await response.text()).includes('do-not-return-this-token'), false);
});
