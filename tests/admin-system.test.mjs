import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const html=readFileSync(new URL('../admin.html',import.meta.url),'utf8');
const js=readFileSync(new URL('../admin-system.js',import.meta.url),'utf8');
const css=readFileSync(new URL('../admin-system.css',import.meta.url),'utf8');
test('System Intelligence Center is owner-only and wired into the classic admin panel',()=>{
  assert.match(html,/data-tab="system" data-admin/);
  assert.match(html,/id="sec-system"/);
  assert.match(html,/admin-system\.js\?v=\d+/);
  assert.match(html,/admin-bundle\.css\?v=\d+/);assert.ok(readFileSync(new URL('../admin-bundle.css',import.meta.url),'utf8').includes('/* admin-system */'));
});
test('System Intelligence uses existing health, version and owner audit endpoints only',()=>{
  assert.match(js,/get\('health'\)/);
  assert.match(js,/get\('version'\)/);
  assert.match(js,/get\('admin\/audit',token\)/);
  assert.doesNotMatch(js,/innerHTML|localStorage|document\.cookie/);
});
test('System Intelligence has responsive and reduced-motion styles',()=>{
  assert.match(css,/@media\(max-width:520px\)/);
  assert.match(css,/@media\(prefers-reduced-motion:reduce\)/);
});
