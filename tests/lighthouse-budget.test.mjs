import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
test('Lighthouse benchmark covers mobile and desktop plus key user-facing routes', async () => {
  const workflow = await read('.github/workflows/lighthouse.yml');
  assert.match(workflow, /home-mobile/);
  assert.match(workflow, /home-desktop/);
  assert.match(workflow, /chat\.html/);
  assert.match(workflow, /features\.html/);
  assert.match(workflow, /upload-artifact@v\d+/);
  assert.match(workflow, /lighthouse-budget\.mjs/);
});
test('Lighthouse budget evaluator checks scores and Core Web Vitals lab metrics', async () => {
  const script = await read('tools/lighthouse-budget.mjs');
  for (const metric of ['performance', 'accessibility', 'best-practices', 'seo', 'largest-contentful-paint', 'cumulative-layout-shift', 'total-blocking-time']) {
    assert.ok(script.includes(metric), `missing ${metric}`);
  }
  assert.match(script, /process\.exit\(failed \? 1 : 0\)/);
});
