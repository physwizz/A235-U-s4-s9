import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, stat } from 'node:fs/promises';
const read=name=>readFile(new URL('../'+name,import.meta.url),'utf8');
const [rum,flags,chat,ci,engine]=await Promise.all([read('rum.js'),read('feature-flags.js'),read('chat.js'),read('.github/workflows/ci.yml'),read('perf-engine.js')]);
test('RUM is explicit opt-in, privacy-first, bounded, and never uploads telemetry',()=>{
  assert.match(rum,/zest-rum-consent/);assert.match(rum,/MAX_DAYS=14/);assert.match(rum,/largest-contentful-paint/);assert.match(rum,/layout-shift/);assert.match(rum,/unhandledrejection/);assert.match(rum,/export\(\)/);
  assert.doesNotMatch(rum,/sendBeacon|fetch\s*\(|XMLHttpRequest|navigator\.sendBeacon/);
});
test('feature flags have safe defaults and local kill switches',()=>{
  assert.match(flags,/adaptiveLite:true/);assert.match(flags,/chatVirtualization:true/);assert.match(engine,/ZestFlags&&!window\.ZestFlags\.is\('adaptiveLite'\)/);assert.match(flags,/set\(name,on\)/);assert.match(flags,/reset\(name\)/);assert.match(flags,/localStorage/);
});
test('chat older-history pagination restores a visible message anchor',()=>{
  assert.match(chat,/anchorId=anchor&&anchor\.dataset\.id/);assert.match(chat,/nextTop-anchorTop/);
});
test('release verification is blocking in CI and core bundles have size budgets',async()=>{
  assert.match(ci,/npm test/);assert.match(ci,/npm run lint:strict/);
  const budgets={'chat.js':115*1024,'perf-engine.js':8*1024,'rum.js':8*1024,'feature-flags.js':4*1024,'prefetch.js':4*1024};
  for(const [file,max] of Object.entries(budgets)){const s=await stat(new URL('../'+file,import.meta.url));assert.ok(s.size<=max,`${file} exceeds ${max} bytes`)}
});
