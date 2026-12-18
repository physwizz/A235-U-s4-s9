import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';

const ctx = { waitUntil() {} };
test('API responses include defense-in-depth browser security headers', async () => {
  const r = await worker.fetch(new Request('https://zestest.velytz.workers.dev/version'), { ZEST: fakeKV() }, ctx);
  assert.equal(r.status, 200);
  assert.match(r.headers.get('strict-transport-security') || '', /max-age=31536000/);
  assert.equal(r.headers.get('x-content-type-options'), 'nosniff');
  assert.equal(r.headers.get('x-frame-options'), 'DENY');
  assert.equal(r.headers.get('referrer-policy'), 'strict-origin-when-cross-origin');
  assert.match(r.headers.get('permissions-policy') || '', /camera=\(\)/);
  assert.match(r.headers.get('content-security-policy') || '', /default-src 'none'/);
  assert.equal(r.headers.get('cross-origin-opener-policy'), 'same-origin');
  assert.equal(r.headers.get('cross-origin-resource-policy'), 'same-origin');
});

test('host validation failures also carry security headers', async () => {
  const r = await worker.fetch(new Request('https://zestest.velytz.workers.dev/version', { headers: { Host: 'evil.example' } }), { ZEST: fakeKV() }, ctx);
  assert.equal(r.status, 421);
  assert.equal(r.headers.get('x-content-type-options'), 'nosniff');
});

test('static hosting policy includes required headers and restrictive CSP directives', () => {
  const h = readFileSync(new URL('../_headers', import.meta.url), 'utf8');
  for (const x of ['Strict-Transport-Security:', 'X-Content-Type-Options: nosniff', 'X-Frame-Options: DENY', 'Referrer-Policy:', 'Permissions-Policy:', 'Content-Security-Policy:']) assert.ok(h.includes(x), `missing ${x}`);
  const csp = h.match(/Content-Security-Policy:\s*(.+)/)?.[1] || '';
  for (const d of ["default-src 'self'", "object-src 'none'", "base-uri 'self'", "form-action 'self'", "frame-ancestors 'none'"]) assert.ok(csp.includes(d), `CSP missing ${d}`);
  assert.ok(!csp.includes("'unsafe-eval'"), 'unsafe-eval must stay disabled');
});

test('HTML does not load third-party executable scripts without SRI', () => {
  const root = new URL('..', import.meta.url);
  for (const f of readdirSync(root).filter(x => x.endsWith('.html'))) {
    const html = readFileSync(new URL('../' + f, import.meta.url), 'utf8');
    for (const m of html.matchAll(/<script\b[^>]*\bsrc=["']([^"']+)["'][^>]*>/gi)) {
      const tag = m[0], src = m[1];
      if (/^https?:\/\//i.test(src) && !/projectzest\.velytz\.workers\.dev|zestest\.velytz\.workers\.dev/i.test(src))
        assert.match(tag, /\bintegrity=["']sha(256|384|512)-/i, `${f} third-party script lacks SRI: ${src}`);
    }
  }
});
