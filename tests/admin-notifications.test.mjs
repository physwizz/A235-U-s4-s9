import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const html=readFileSync(new URL('../admin.html',import.meta.url),'utf8');
const js=readFileSync(new URL('../admin-notifications.js',import.meta.url),'utf8');
const css=readFileSync(new URL('../admin-notifications.css',import.meta.url),'utf8');
test('Notification Center is owner-only and connected to the classic admin panel',()=>{
  assert.match(html,/data-tab="notifications" data-admin/);
  assert.match(html,/id="sec-notifications"/);
  assert.match(html,/admin-notifications\.js\?v=\d+/);
  assert.match(html,/admin-bundle\.css\?v=\d+/);assert.ok(readFileSync(new URL('../admin-bundle.css',import.meta.url),'utf8').includes('/* admin-notifications */'));
});
test('Notification Center reads only existing health and owner audit endpoints',()=>{
  assert.match(js,/get\('health'\)/);
  assert.match(js,/get\('admin\/audit',token\)/);
  assert.doesNotMatch(js,/innerHTML|document\.cookie|Authorization\s*:\s*['"]Basic/);
});
test('Notification preferences are local, opt-in, and browser notifications require permission',()=>{
  assert.match(js,/localStorage\.setItem\(KEY/);
  assert.match(js,/Notification\.requestPermission\(\)/);
  assert.match(js,/setInterval\(\(\)=>\{if\(sessionStorage\.getItem\('zadm'\)\)/);
});
test('Notification Center styles support health states and reduced motion',()=>{
  assert.match(css,/data-state="bad"/);
  assert.match(css,/data-state="warn"/);
  assert.match(css,/prefers-reduced-motion:reduce/);
});
