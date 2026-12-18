import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';

const PW = 'pw-for-tests';
const mkEnv = () => ({ ZEST: fakeKV(), ADMIN_PASSWORD: PW, ALLOW_RAW_AUTH: '1' });
const call = (e, path, method = 'GET', body, auth = true) => worker.fetch(new Request('https://zestest.example.workers.dev' + path, {
  method,
  headers: { 'Content-Type': 'application/json', ...(auth ? { Authorization: 'Bearer ' + PW } : {}), 'CF-Connecting-IP': '1.2.3.4' },
  body: body === undefined ? undefined : JSON.stringify(body),
}), e, { waitUntil() {} });

test('community projects: add, list publicly, edit, delete', async () => {
  const e = mkEnv();
  assert.deepEqual(await (await call(e, '/projects', 'GET', undefined, false)).json(), []);

  const add = await call(e, '/admin/projects', 'POST', { title: 'Zest Kernel', url: 'https://example.com/k', description: 'A kernel', author: 'Boda', tag: 'Kernel', image: 'https://example.com/c.webp' });
  assert.equal(add.status, 200);
  const p = await add.json();
  assert.ok(p.id);

  const pub = await (await call(e, '/projects', 'GET', undefined, false)).json();
  assert.equal(pub.length, 1);
  assert.equal(pub[0].title, 'Zest Kernel');
  assert.equal(pub[0].tag, 'Kernel');

  const put = await call(e, '/admin/projects/' + p.id, 'PUT', { title: 'Zest Kernel 2', url: 'https://example.com/k2' });
  assert.equal(put.status, 200);
  assert.equal((await put.json()).title, 'Zest Kernel 2');

  const adminList = await (await call(e, '/admin/projects')).json();
  assert.equal(adminList.projects.length, 1);

  assert.equal((await call(e, '/admin/projects/' + p.id, 'DELETE')).status, 200);
  assert.deepEqual(await (await call(e, '/admin/projects')).json().then((j) => j.projects), []);
});

test('community projects: validation and auth', async () => {
  const e = mkEnv();
  assert.equal((await call(e, '/admin/projects', 'POST', { title: 'x', url: 'http://insecure.com' })).status, 400);
  assert.equal((await call(e, '/admin/projects', 'POST', { title: '', url: 'https://a.com' })).status, 400);
  assert.equal((await call(e, '/admin/projects', 'POST', { title: 'x', url: 'https://a.com', image: 'javascript:alert(1)' })).status, 400);
  assert.equal((await call(e, '/admin/projects', 'POST', { title: 'x', url: 'https://a.com', evil: 1 })).status, 400);
  assert.equal((await call(e, '/admin/projects', 'POST', { title: 'x', url: 'https://a.com' }, false)).status, 401);
  assert.equal((await call(e, '/admin/projects/nope', 'PUT', { title: 'x', url: 'https://a.com' })).status, 404);
});
