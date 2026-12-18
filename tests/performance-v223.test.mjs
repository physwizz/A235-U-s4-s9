import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
const [engine,fx] = await Promise.all([read('perf-engine.js'),read('fx.js')]);
test('runtime scheduler exposes idle work helpers and avoids hidden-tab work',()=>{
  assert.match(engine,/window\.ZestRuntime=/);
  assert.match(engine,/canRunDecorative/);
  assert.match(engine,/scheduleIdle/);
  assert.match(engine,/cancelIdle/);
  assert.match(engine,/document\.hidden/);
});
test('decorative effects detach when page is hidden or runtime enters lite mode',()=>{
  assert.match(fx,/addEventListener\('zperfmode',sync\)/);
  assert.match(fx,/addEventListener\('visibilitychange',sync\)/);
  assert.match(fx,/removeEventListener\('pointermove',onMove\)/);
  assert.match(fx,/window\.ZestPerf&&window\.ZestPerf\.isLite\(\)/);
});
