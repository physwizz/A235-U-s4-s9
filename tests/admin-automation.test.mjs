import test from 'node:test';
import assert from 'node:assert/strict';
import { DEFAULT_RULES, evaluateOperations, summarizeRun, buildOperationsReport } from '../admin-automation-core.js';

test('healthy operations produce a positive finding', () => {
  const result = evaluateOperations({ health: { ok: true, kv: true, cron_age_min: 10, backup: { ok: true } }, audit: [], now: 1000000 });
  assert.equal(result.length, 1); assert.equal(result[0].severity, 'ok');
});

test('critical health, storage and backup problems are surfaced', () => {
  const result = evaluateOperations({ health: { ok: false, kv: false, cron_age_min: 10, backup: { ok: false } }, audit: [], now: 1000000 });
  assert.deepEqual(result.filter(x => x.severity === 'critical').map(x => x.key), ['health', 'storage', 'backup']);
});

test('audit rule flags repeated deletes in the last hour only', () => {
  const now = 10_000_000, audit = Array.from({ length: 5 }, (_, i) => ({ m: 'DELETE', t: now - i * 1000 }));
  assert.ok(evaluateOperations({ health: { ok: true, kv: true, cron_age_min: 1, backup: { ok: true } }, audit, now }).some(x => x.key === 'audit'));
  assert.ok(!evaluateOperations({ health: { ok: true, kv: true, cron_age_min: 1, backup: { ok: true } }, audit, rules: { ...DEFAULT_RULES, audit: false }, now }).some(x => x.key === 'audit'));
});

test('summary counts severities and report applies its selected period', () => {
  const findings = [{ severity: 'critical' }, { severity: 'warning' }, { severity: 'ok' }];
  assert.deepEqual(summarizeRun(findings), { total: 3, critical: 1, warning: 1, ok: 1 });
  const now = 20 * 86400000, runs = [{ at: now - 86400000 }, { at: now - 10 * 86400000 }];
  assert.equal(buildOperationsReport(runs, 'week', now).runs.length, 1);
});
