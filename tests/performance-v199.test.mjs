import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
const [engine, cache, chat, html, css] = await Promise.all([
  read('perf-engine.js'), read('chat-cache.js'), read('chat.js'), read('chat.html'), read('style.css')
]);
test('adaptive performance engine uses local device and connection hints without telemetry', () => {
  assert.match(engine, /saveData/);
  assert.match(engine, /effectiveType/);
  assert.match(engine, /deviceMemory/);
  assert.match(engine, /longtask/);
  assert.match(engine, /zperfmode/);
  assert.doesNotMatch(engine, /sendBeacon|fetch\s*\(/);
});
test('IndexedDB media cache is bounded and failure tolerant', () => {
  assert.match(cache, /indexedDB\.open/);
  assert.match(cache, /MAX_ITEMS\s*=\s*20/);
  assert.match(cache, /MAX_CHARS\s*=\s*12\s*\*\s*1024\s*\*\s*1024/);
  assert.match(cache, /req\.onerror/);
  assert.match(chat, /ZestChatCache\.get/);
  assert.match(chat, /ZestChatCache\.put/);
});
test('chat rendering and media requests adapt to constrained devices', () => {
  assert.match(chat, /rootMargin:\(window\.ZestPerf/);
  assert.match(chat, /net\.saveData/);
  assert.match(chat, /slice\(0,batch\)/);
  assert.match(chat, /requestAnimationFrame/);
  assert.match(html, /chat-cache\.js\?v=\d+/);
  assert.match(css, /\.z-perf-lite/);
});
