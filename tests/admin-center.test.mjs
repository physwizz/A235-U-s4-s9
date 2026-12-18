import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
const root=join(dirname(fileURLToPath(import.meta.url)),'..');
const read=f=>readFileSync(join(root,f),'utf8');
test('Admin Command Center and Security Center are connected to the admin page',()=>{
  const html=read('admin.html'),js=read('admin-center.js');
  assert.match(html,/admin-center\.js\?v=\d+/);
  assert.match(html,/admin-bundle\.css\?v=\d+/);
  assert.match(read('admin-bundle.css'),/admin-center/);
  assert.match(html,/data-tab="security" data-admin/);
  assert.match(html,/id="sec-security"/);
  for(const route of ['admin/releases','admin/suggestions','admin/sessions','admin/audit','admin/last-login'])assert.ok(js.includes(route),`missing ${route}`);
  assert.match(js,/admin\/sessions\/.*DELETE/);
  assert.doesNotMatch(js,/sessionToken|Authorization.*innerHTML/);
});
test('Chat search has accessible feedback and keyboard shortcuts',()=>{
  const html=read('chat.html'),js=read('chat.js'),css=read('chat.css');
  assert.match(html,/id="searchHint" aria-live="polite"/);
  assert.match(html,/id="found" role="list" aria-live="polite" aria-busy="false"/);
  assert.match(js,/e\.key\.toLowerCase\(\)==='k'/);
  assert.match(js,/e\.key==='\/'/);
  assert.match(js,/Searching messages…/);
  assert.match(css,/ch-search-hint/);
});
