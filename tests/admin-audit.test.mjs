import test from 'node:test';
import assert from 'node:assert/strict';
import { AUDIT_MAX, auditPath, isAuditable, auditAdmin, readAudit } from '../zestest/admin-audit.js';

test('audit records only successful admin mutations', () => {
  assert.equal(isAuditable('POST', '/admin/releases', 201), true);
  assert.equal(isAuditable('get', '/admin/releases', 200), false);
  assert.equal(isAuditable('DELETE', '/admin/releases', 403), false);
  assert.equal(isAuditable('POST', '/public/suggestions', 201), false);
});

test('audit paths normalize identifiers and strip query strings', () => {
  assert.equal(auditPath('/admin/releases/123456?token=secret'), '/admin/releases/:id');
  assert.equal(auditPath('/admin/cache/purge'), '/admin/cache/purge');
  assert.ok(auditPath('/admin/' + 'x'.repeat(200)).length <= 100);
});

test('audit writer bounds records and stores metadata only', async () => {
  let saved;
  const env = { ZEST: { get: async () => Array.from({ length: AUDIT_MAX }, (_, i) => ({ t: i, m: 'POST', p: '/admin/test', s: 200, cc: 'EG' })), put: async (_k, v) => { saved = JSON.parse(v); } } };
  await auditAdmin(env, { method: 'DELETE', cf: { country: 'eg; DROP' }, headers: new Headers() }, '/admin/releases/123', 204, 999);
  assert.equal(saved.length, AUDIT_MAX);
  assert.equal(saved.at(-1).cc, '??');
  assert.deepEqual(Object.keys(saved.at(-1)).sort(), ['cc', 'm', 'p', 's', 't']);
  assert.equal(saved.at(-1).p, '/admin/releases/:id');
});

test('audit reader tolerates malformed KV and caps returned records', async () => {
  assert.deepEqual(await readAudit({ ZEST: { get: async () => ({ malformed: true }) } }), []);
  const rows = Array.from({ length: AUDIT_MAX + 10 }, (_, t) => ({ t, m: 'POST', p: '/admin/x' }));
  const result = await readAudit({ ZEST: { get: async () => rows } });
  assert.equal(result.length, AUDIT_MAX);
  assert.equal(result[0].t, AUDIT_MAX + 9);
});
