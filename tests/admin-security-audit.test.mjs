import test from 'node:test';
import assert from 'node:assert/strict';
import { filterAudit, summarizeAudit, auditCsv } from '../admin-security-audit-core.js';

const rows = [
  { t: Date.parse('2026-12-01T10:00:00Z'), m: 'POST', p: '/admin/releases', s: 200, cc: 'EG' },
  { t: Date.parse('2026-12-02T10:00:00Z'), m: 'PATCH', p: '/admin/releases/:id', s: 200, cc: 'US' },
  { t: Date.parse('2026-12-03T10:00:00Z'), m: 'DELETE', p: '/admin/releases/:id', s: 204, cc: 'EG' },
];

test('filters audit entries by method, country and date', () => {
  assert.deepEqual(filterAudit(rows, { method: 'DELETE', country: 'EG' }), [rows[2]]);
  assert.deepEqual(filterAudit(rows, { from: '2026-12-02', to: '2026-12-02' }), [rows[1]]);
  assert.deepEqual(filterAudit(rows, { query: 'releases/:id' }), [rows[1], rows[2]]);
});

test('summarizes activity categories', () => {
  assert.deepEqual(summarizeAudit(rows), { total: 3, creates: 1, updates: 1, deletes: 1, countries: 2 });
});

test('exports CSV with quoted and escaped values', () => {
  const csv = auditCsv([{ t: 0, m: 'POST', p: '/admin/a,"b', s: 200, cc: 'EG' }]);
  assert.match(csv, /"POST","\/admin\/a,""b","200","EG"/);
});
