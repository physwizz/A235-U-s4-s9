import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const html=readFileSync(new URL('../admin.html',import.meta.url),'utf8');
const js=readFileSync(new URL('../admin-analytics.js',import.meta.url),'utf8');
const css=readFileSync(new URL('../admin-analytics.css',import.meta.url),'utf8');
test('Analytics is owner-only and wired into the classic admin panel',()=>{
 assert.match(html,/data-tab="analytics" data-admin/);
 assert.match(html,/id="sec-analytics"/);
 assert.match(html,/admin-analytics\.js\?v=\d+/);
 assert.match(html,/admin-bundle\.css\?v=\d+/);assert.ok(readFileSync(new URL('../admin-bundle.css',import.meta.url),'utf8').includes('/* admin-analytics */'));
});
test('Analytics uses existing authenticated endpoints and no invented API routes',()=>{
 assert.match(js,/admin\/dl-refs\?months=/);
 assert.match(js,/admin\/releases/);
 assert.match(js,/Authorization:\s*'Bearer '\+token/);
 assert.doesNotMatch(js,/innerHTML|document\.cookie|admin\/analytics|admin\/daily/);
});
test('Analytics supports bounded 3, 6 and 12 month reports and CSV export',()=>{
 assert.match(js,/\[\[3,/);
 assert.match(js,/\[6,/);
 assert.match(js,/\[12,/);
 assert.match(js,/project-zest-analytics\.csv/);
 assert.match(js,/csvCell/);
});
test('Analytics styles remain scoped and responsive',()=>{
 assert.match(css,/body\.adm \.ax-card/);
 assert.match(css,/@media\(max-width:700px\)/);
 assert.match(css,/prefers-reduced-motion:reduce/);
});
