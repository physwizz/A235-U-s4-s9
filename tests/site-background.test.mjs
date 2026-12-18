import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const ORIGIN = 'https://projectzest.velytz.workers.dev', PASSWORD = 'owner-test-password';
const context = { waitUntil() {} };
const env = () => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PASSWORD });
const call = (e, path, { method = 'GET', auth, body } = {}) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
  method, headers: { Origin: ORIGIN, ...(auth ? { Authorization: 'Bearer ' + auth } : {}), ...(body ? { 'Content-Type': 'application/json' } : {}) }, body: body ? JSON.stringify(body) : undefined,
}), e, context);
const token = async (e) => (await (await call(e, '/admin/session', { method: 'POST', auth: PASSWORD })).json()).token;
const PNG = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';

test('site has no background by default', async () => {
  const d = await (await call(env(), '/site')).json();
  assert.equal(d.bg, '');
});

test('owner can upload a background, the image is served, and banner settings are kept', async () => {
  const e = env(), t = await token(e);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { banner: 'hi', maint: false, channel: '' } })).status, 200);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: 'upload', bgData: PNG } })).status, 200);
  const site = await (await call(e, '/admin/site', { auth: t })).json();
  assert.equal(site.banner, 'hi');
  assert.equal(site.bg, 'upload');
  const pub = await (await call(e, '/site')).json();
  assert.match(pub.bg, /\/site\/bg\?v=\d+$/);
  const img = await call(e, '/site/bg');
  assert.equal(img.status, 200);
  assert.equal(img.headers.get('Content-Type'), 'image/png');
  assert.ok((await img.arrayBuffer()).byteLength > 10);
  // saving the banner again must not wipe the background
  await call(e, '/admin/site', { method: 'PUT', auth: t, body: { banner: 'again', maint: false, channel: '' } });
  assert.equal((await (await call(e, '/admin/site', { auth: t })).json()).bg, 'upload');
});

test('background accepts https links only and can be reset', async () => {
  const e = env(), t = await token(e);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: 'http://x.test/a.jpg' } })).status, 400);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: 'javascript:alert(1)' } })).status, 400);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: 'upload', bgData: 'data:text/html;base64,PGI+' } })).status, 400);
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: 'https://x.test/a.jpg' } })).status, 200);
  assert.equal((await (await call(e, '/site')).json()).bg, 'https://x.test/a.jpg');
  assert.equal((await call(e, '/admin/site', { method: 'PUT', auth: t, body: { bg: '' } })).status, 200);
  assert.equal((await (await call(e, '/site')).json()).bg, '');
});

test('background cannot be changed without logging in', async () => {
  assert.equal((await call(env(), '/admin/site', { method: 'PUT', body: { bg: 'https://x.test/a.jpg' } })).status, 401);
});
