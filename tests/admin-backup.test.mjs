import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const source = readFileSync(new URL('../admin-plus.js', import.meta.url), 'utf8');
const html = readFileSync(new URL('../admin.html', import.meta.url), 'utf8');

test('Admin backup exports a versioned SHA-256 integrity envelope', () => {
  assert.match(source, /format:'project-zest-admin-backup',version:1/);
  assert.match(source, /crypto\.subtle\.digest\('SHA-256'/);
  assert.match(source, /checksum:\{algorithm:'SHA-256',value:checksum\}/);
});

test('Admin restore validates size, schema, checksum, and HTTPS release URLs', () => {
  assert.match(source, /f\.size>5\*1024\*1024/);
  assert.match(source, /parsed\.version!==1/);
  assert.match(source, /actual!==parsed\.checksum\.value/);
  assert.match(source, /list\.length>500/);
  assert.match(source, /\^https:/);
});

test('Admin restore previews changes and preserves legacy backup compatibility', () => {
  assert.match(source, /const preview=`Backup preview/);
  assert.match(source, /if\(!confirm\(preview\)\)return/);
  assert.match(source, /payload=parsed/);
  assert.match(source, /exported only; not restored/);
  assert.match(html, /admin-plus\.js\?v=\d+/);
});
