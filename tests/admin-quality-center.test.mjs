import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const read = (name) => readFile(new URL(name, root), 'utf8');

test('quality center registers five independent admin areas', async () => {
  const js = await read('admin-quality-center.js');
  for (const name of ['performance', 'integrations', 'permissions', 'accessibility', 'release']) assert.match(js, new RegExp(`\\['${name}'`));
});

test('quality center does not persist or transmit diagnostic payloads', async () => {
  const js = await read('admin-quality-center.js');
  assert.doesNotMatch(js, /localStorage|sendBeacon|navigator\.sendBeacon|method:\s*['"]POST['"]/);
  assert.match(js, /cache:\s*['"]no-store['"]/);
});

test('quality center keeps permission and release checks read-only', async () => {
  const js = await read('admin-quality-center.js');
  assert.match(js, /لا يغيّر أدوار الفريق أو صلاحيات الخادم/);
  assert.match(js, /لا يتم النشر أو تغيير إعدادات الإنتاج/);
});

test('quality center CSS supports visible keyboard focus and reduced motion', async () => {
  const css = await read('admin-quality-center.css');
  assert.match(css, /:focus-visible/);
  assert.match(css, /prefers-reduced-motion/);
});
