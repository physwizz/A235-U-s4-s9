import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, stat } from 'node:fs/promises';
const read=name=>readFile(new URL('../'+name,import.meta.url),'utf8');
const [page,css,js,engine,settings]=await Promise.all(['performance.html','performance.css','performance.js','perf-engine.js','settings.html'].map(read));
test('Performance Center exposes live Web Vitals and local diagnostics controls',()=>{
  for(const id of ['lcp','inp','cls','fcp','adaptive','rumConsent','refresh','export','clear'])assert.ok(page.includes(`id="${id}"`),`missing ${id}`);
  assert.match(js,/ZestPerf\.snapshot/);assert.match(js,/ZestRUM\.enable/);assert.match(js,/URL\.createObjectURL/);
});
test('Adaptive setting changes immediately re-evaluate the experience mode',()=>{
  assert.match(engine,/zfeaturechange/);assert.match(engine,/adaptive setting changed/);assert.match(engine,/recheck:/);
  assert.match(page,/Performance Center/);assert.match(settings,/performance\.html/);
});
test('Performance Center has responsive layout and no telemetry endpoint',async()=>{
  assert.match(css,/@media\(max-width:760px\)/);assert.doesNotMatch(js,/fetch\s*\(|sendBeacon|XMLHttpRequest/);
  for(const file of ['performance.js','performance.css'])assert.ok((await stat(new URL('../'+file,import.meta.url))).size<20*1024);
});
