// v133: Lite mode turns itself on for slow connections (3G / under 1.5 Mbps) as well as for weak phones, unless the visitor chose.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import vm from 'node:vm';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const SRC = readFileSync(join(root, 'app.js'), 'utf8');
const lite = SRC.slice(0, SRC.indexOf('\n})();') + 6); // only the window.zLite block (it runs first and needs almost nothing)

function zlite({ connection, deviceMemory, hardwareConcurrency, stored = null, reduced = false }) {
  const attrs = {}, store = stored ? { zlite: stored } : {};
  const window = {};
  vm.runInContext(lite, vm.createContext({
    window,
    document: { documentElement: { setAttribute: (k, v) => { attrs[k] = v; } } },
    navigator: { connection, deviceMemory, hardwareConcurrency },
    matchMedia: () => ({ matches: reduced }),
    localStorage: { getItem: (k) => store[k] ?? null, setItem: (k, v) => { store[k] = v; } },
  }));
  return { z: window.zLite, attrs };
}
const GOOD = { deviceMemory: 6, hardwareConcurrency: 8 };

test('Lite mode: a good phone on a good connection stays full', () => {
  assert.equal(zlite({ ...GOOD, connection: { effectiveType: '4g', downlink: 10 } }).z.on(), false);
  assert.equal(zlite({ ...GOOD }).z.on(), false, 'browsers that do not report a connection (Safari, Firefox) are left alone');
});

test('Lite mode: 3G, 2G, a slow measured speed and Data Saver turn it on by themselves', () => {
  for (const c of [{ effectiveType: '3g' }, { effectiveType: 'slow-2g' }, { effectiveType: '4g', downlink: 0.8 }, { saveData: true }])
    assert.equal(zlite({ ...GOOD, connection: c }).z.on(), true, JSON.stringify(c));
  const { z, attrs } = zlite({ ...GOOD, connection: { effectiveType: '3g' } });
  assert.equal(attrs['data-lite'], 'on');
  assert.equal(z.auto(), true, 'it is the automatic choice, so the page can tell the visitor');
});

test('Lite mode: the visitor\'s own choice always wins over the automatic one', () => {
  assert.equal(zlite({ ...GOOD, connection: { effectiveType: '3g' }, stored: 'off' }).z.on(), false);
  assert.equal(zlite({ ...GOOD, connection: { effectiveType: '4g' }, stored: 'on' }).z.on(), true);
});
