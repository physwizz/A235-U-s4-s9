import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
const [engine,prefetch,chat,server,cache,headers,html,sw,core] = await Promise.all([
  read('perf-engine.js'),read('prefetch.js'),read('chat.js'),read('zestest/parts/chat.js'),
  read('zestest/public-cache.js'),read('_headers'),read('chat.html'),read('sw.js'),read('zestest/parts/core.js')
]);
test('performance intelligence records local Web Vitals signals without transmitting telemetry',()=>{
  assert.match(engine,/largest-contentful-paint/);assert.match(engine,/layout-shift/);assert.match(engine,/observe\('event'/);
  assert.match(engine,/longTasks/);assert.match(engine,/window\.ZestPerf/);assert.doesNotMatch(engine,/sendBeacon|fetch\s*\(/);
});
test('predictive prefetch is intent-driven and respects data-saving connections',()=>{
  assert.match(prefetch,/pointerover/);assert.match(prefetch,/focusin/);assert.match(prefetch,/saveData/);
  assert.match(prefetch,/slow-2g\|2g\|3g/);assert.match(prefetch,/max=3/);assert.match(html,/prefetch\.js\?v=\d+/);
});
test('chat releases long-lived resources on pagehide and restores on pageshow',()=>{
  assert.match(chat,/searchWorker\.terminate\(\)/);assert.match(chat,/messageObserver\.disconnect\(\)/);
  assert.match(chat,/rowSync\.disconnect\(\)/);assert.match(chat,/typingCleanupTimer=null/);assert.match(chat,/addEventListener\('pageshow'/);
});
test('SQLite adds safe indexes for high-frequency ordered lookups',()=>{
  assert.match(server,/CREATE INDEX IF NOT EXISTS idx_msgs_uid_id ON msgs\(uid, id DESC\)/);
  assert.match(server,/idx_profiles_seen/);assert.match(server,/idx_reports_ts/);assert.match(server,/idx_posts_ts/);
});
test('public edge cache can serve stale content during transient origin failures',()=>{
  assert.match(cache,/stale-if-error=86400/);assert.match(cache,/s-maxage=30/);assert.match(headers,/\*\.avif/);
});
test('existing offline navigation caching and API protection remain enabled',()=>{
  assert.match(sw,/caches\.match\(r\)/);assert.match(sw,/keep\(e,r,res\)/);assert.match(core,/PUB_LIMITER/);
});

test('critical client bundles stay within regression budgets',async()=>{
  const {stat}=await import('node:fs/promises');
  const limits={'chat.js':110*1024,'perf-engine.js':6*1024+64,'prefetch.js':4*1024,'chat-search-worker.js':4*1024,'style.css':75*1024};
  for(const [file,max] of Object.entries(limits)){const info=await stat(new URL('../'+file,import.meta.url));assert.ok(info.size<=max,`${file} grew to ${info.size} bytes (budget ${max})`)}
});

test('memory pressure switches to lite mode and releases disposable chat caches',()=>{
  assert.match(engine,/memorypressure/);assert.match(engine,/reportMemoryPressure/);assert.match(engine,/pressureUntil/);
  assert.match(chat,/zmemorypressure/);assert.match(chat,/imgCache\.clear\(\)/);assert.match(chat,/searchWorker\.terminate\(\)/);
  assert.match(chat,/while\(profs\.size>100\)/);
});
