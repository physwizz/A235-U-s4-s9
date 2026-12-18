import test from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, writeFileSync, readFileSync, mkdirSync, chmodSync, symlinkSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { deflateRawSync, crc32 } from 'node:zlib';
import { listZip, selectFiles, gitSha, asText, parseRepo, planMirror, chunkTree } from '../admin-gitpush-core.js';

// tiny zip writer so the test does not depend on a zip binary
function makeZip(files) {
  const locals = [], central = [];
  let off = 0;
  for (const f of files) {
    const name = Buffer.from(f.name);
    const raw = Buffer.from(f.data ?? '');
    const data = f.store ? raw : deflateRawSync(raw);
    const crc = crc32(raw);
    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0); lh.writeUInt16LE(20, 4); lh.writeUInt16LE(0x800, 6); lh.writeUInt16LE(f.store ? 0 : 8, 8);
    lh.writeUInt32LE(crc, 14); lh.writeUInt32LE(data.length, 18); lh.writeUInt32LE(raw.length, 22); lh.writeUInt16LE(name.length, 26);
    locals.push(lh, name, data);
    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0); ch.writeUInt16LE((3 << 8) | 20, 4); ch.writeUInt16LE(20, 6); ch.writeUInt16LE(0x800, 8); ch.writeUInt16LE(f.store ? 0 : 8, 10);
    ch.writeUInt32LE(crc, 16); ch.writeUInt32LE(data.length, 20); ch.writeUInt32LE(raw.length, 24); ch.writeUInt16LE(name.length, 28);
    ch.writeUInt32LE(((f.mode ?? 0o100644) << 16) >>> 0, 38); ch.writeUInt32LE(off, 42);
    central.push(ch, name);
    off += 30 + name.length + data.length;
  }
  const cd = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0); end.writeUInt16LE(files.length, 8); end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(cd.length, 12); end.writeUInt32LE(off, 16);
  return new Uint8Array(Buffer.concat([...locals, cd, end]));
}

test('reads stored and deflated entries, unicode names and unix modes', async () => {
  const zip = makeZip([
    { name: 'proj/', mode: 0o040755 },
    { name: 'proj/index.html', data: '<h1>مرحبا</h1>\n'.repeat(50) },
    { name: 'proj/run.sh', data: '#!/bin/sh\n', mode: 0o100755, store: true },
    { name: 'proj/صورة.bin', data: Buffer.from([0, 1, 2, 255]) },
    { name: '__MACOSX/proj/._x', data: 'junk' },
  ]);
  const entries = listZip(zip);
  assert.equal(entries.length, 5);
  const files = selectFiles(entries);
  assert.deepEqual(files.map((f) => [f.path, f.mode]), [['index.html', '100644'], ['run.sh', '100755'], ['صورة.bin', '100644']]);
  assert.equal(new TextDecoder().decode(await files[0].read()), '<h1>مرحبا</h1>\n'.repeat(50));
  assert.deepEqual([...await files[2].read()], [0, 1, 2, 255]);
});

test('reads a zip made by the real zip tool when available', async (t) => {
  try { execFileSync('zip', ['-v'], { stdio: 'ignore' }); } catch { return t.skip('zip not installed'); }
  const dir = mkdtempSync(join(tmpdir(), 'gp-'));
  mkdirSync(join(dir, 'site/a'), { recursive: true });
  writeFileSync(join(dir, 'site/a/x.txt'), 'hello\n');
  writeFileSync(join(dir, 'site/tool.sh'), 'echo hi\n'); chmodSync(join(dir, 'site/tool.sh'), 0o755);
  symlinkSync('a/x.txt', join(dir, 'site/link'));
  execFileSync('zip', ['-qry', 'out.zip', 'site'], { cwd: dir });
  const files = selectFiles(listZip(readFileSync(join(dir, 'out.zip'))), { folder: 'web/' });
  const by = Object.fromEntries(files.map((f) => [f.path, f]));
  assert.equal(by['web/tool.sh'].mode, '100755');
  assert.equal(by['web/link'].mode, '120000');
  assert.equal(new TextDecoder().decode(await by['web/a/x.txt'].read()), 'hello\n');
});

test('git sha matches git hash-object', async () => {
  assert.equal(await gitSha(new TextEncoder().encode('hello\n')), 'ce013625030ba8dba906f756967f9e9ca394464a');
  assert.equal(await gitSha(new Uint8Array()), 'e69de29bb2d1d6434b8b29ae775ad8c2e48c5391');
});

test('text detection keeps binary and invalid utf-8 out of inline trees', () => {
  assert.equal(asText(new TextEncoder().encode('سلام')), 'سلام');
  assert.equal(asText(new Uint8Array([0x89, 0x50, 0x00])), null);
  assert.equal(asText(new Uint8Array([0xff, 0xfe, 0x41])), null);
  assert.equal(asText(new Uint8Array(10), 5), null);
});

test('parses repo inputs', () => {
  assert.deepEqual(parseRepo('https://github.com/dayrdead-dev/Project-Zest.git'), { owner: 'dayrdead-dev', name: 'Project-Zest' });
  assert.deepEqual(parseRepo('a/b'), { owner: 'a', name: 'b' });
  assert.deepEqual(parseRepo('b', 'a'), { owner: 'a', name: 'b' });
});

test('mirror plan: reuses unchanged/known blobs, inlines text, uploads binary, counts removals', () => {
  const files = [
    { path: 'same.txt', mode: '100644', sha: 's1', text: 'x' },
    { path: 'moved.png', mode: '100644', sha: 'k1', text: null },
    { path: 'new.js', mode: '100644', sha: 'n1', text: 'js' },
    { path: 'new.png', mode: '100644', sha: 'n2', text: null },
  ];
  const existing = new Map([['same.txt', { sha: 's1', mode: '100644' }], ['old.png', { sha: 'k1', mode: '100644' }], ['gone.md', { sha: 'g', mode: '100644' }]]);
  const plan = planMirror(files, existing, new Set(['s1', 'k1', 'g']));
  assert.equal(plan.unchanged, 1);
  assert.equal(plan.removed, 2);
  assert.deepEqual(plan.upload.map((f) => f.path), ['new.png']);
  assert.deepEqual(plan.tree.map((e) => [e.path, e.sha || 'inline']), [['same.txt', 's1'], ['moved.png', 'k1'], ['new.js', 'inline']]);
});

test('tree chunks respect entry and byte limits', () => {
  const e = (n) => ({ path: 'f', content: 'x'.repeat(n) });
  assert.deepEqual(chunkTree([e(1), e(1), e(1)], 2).map((c) => c.length), [2, 1]);
  assert.deepEqual(chunkTree([e(6), e(6), e(1)], 99, 10).map((c) => c.length), [1, 2]);
});

test('admin page wires the GitPush tab and only admin.html may reach api.github.com', () => {
  const html = readFileSync(new URL('../admin.html', import.meta.url), 'utf8');
  assert.match(html, /data-tab="gitpush" data-admin/);
  assert.match(html, /id="sec-gitpush"/);
  assert.match(html, /admin-gitpush\.js\?v=/);
  const h = readFileSync(new URL('../_headers', import.meta.url), 'utf8');
  const global = h.match(/^\/\*\n(?: {2}.+\n)*/m)[0];
  assert.ok(!global.includes('api.github.com'), 'global CSP must not allow api.github.com');
  const admin = h.slice(h.indexOf('\n/admin.html'));
  assert.match(admin, /! Content-Security-Policy\n {2}Content-Security-Policy: [^\n]*connect-src [^;\n]*https:\/\/api\.github\.com/);
});
