import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { ROUTES } from '../zestest/chain.js';
import { fakeKV } from './fake-kv.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev';
const env = () => ({ ZEST: fakeKV(), ADMIN_PASSWORD: 'pw-for-tests' });
const get = (e, p) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + p, { headers: { Origin: ORIGIN } }), e, { waitUntil() {} });

test('every public GET route in the table answers (not 404)', async () => {
  const e = env();
  for (const p of ['/', '/roms', '/latest', '/site', '/rss', '/push/key', '/health'])
    assert.notEqual((await get(e, p)).status, 404, p);
});

test('admin routes need a login: 401 without one', async () => {
  const e = env();
  for (const p of ['/admin/releases', '/admin/verify', '/admin/site', '/admin/team', '/admin/log', '/admin/trash', '/admin/2fa'])
    assert.equal((await get(e, p)).status, 401, p);
});

test('the route table names a layer for each entry', () => {
  const layers = new Set(['chat', 'monitor', 'auth', 'core', 'extras', 'bot']);
  assert.ok(ROUTES.length >= 10);
  for (const [path, layer] of ROUTES) assert.ok(path && layers.has(layer), path + ' -> ' + layer);
});
