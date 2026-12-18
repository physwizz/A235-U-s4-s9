import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, stat } from 'node:fs/promises';
const read=name=>readFile(new URL('../'+name,import.meta.url),'utf8');
const [api,page,ui,css,settings,worker,build]=await Promise.all(['resilience.js','resilience.html','resilience-page.js','resilience.css','settings.html','sw.js','tools/build.py'].map(read));
test('offline queue is explicit, bounded and never auto-transmits user data',()=>{
  assert.match(api,/async enqueue\(payload,kind\)/);assert.match(api,/async flush\(handler\)/);assert.match(api,/handler\(item\)/);
  assert.match(api,/200000/);assert.doesNotMatch(api,/fetch\s*\(|sendBeacon|XMLHttpRequest/);
  assert.match(page,/Nothing is sent automatically/);assert.match(ui,/Sample task saved locally/);
});
test('crash recovery stores only short diagnostics and supports explicit draft restore',()=>{
  assert.match(api,/saveDraft\('__last_crash__'/);assert.match(api,/restoreDraft\(key\)/);assert.match(api,/unhandledrejection/);assert.match(api,/clearDraft\(key\)/);
});
test('backup import is schema checked and limited to safe preference keys',()=>{
  assert.match(api,/format:'project-zest-settings'/);assert.match(api,/const SETTINGS=\['zlang','ztheme','zlite','zcolor','zhue','zgold'\]/);
  assert.match(api,/validPref/);assert.match(api,/Unsupported or invalid backup/);assert.doesNotMatch(api,/password|token|cookie|chatHistory/i);
});
test('accessibility settings apply contrast, larger text and reduced motion',()=>{
  for(const id of ['contrast','font','motion'])assert.ok(page.includes(`id="${id}"`));
  assert.match(css,/data-z-contrast/);assert.match(css,/data-z-font/);assert.match(css,/data-z-motion/);assert.match(api,/setAccessibility/);
});
test('resilience tools are discoverable and cached for offline use',async()=>{
  assert.match(settings,/resilience\.html/);assert.match(page,/aria-live="polite"/);assert.match(build,/PRE_FROM/);
  assert.ok((await stat(new URL('../resilience.js',import.meta.url))).size<15*1024);
});
test('service worker does not automatically replay generic queued user tasks',()=>{
  assert.match(worker,/zest-suggest/);assert.doesNotMatch(worker,/zest-resilience/);
});
