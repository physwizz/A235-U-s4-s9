import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';

const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
const [engine, quality, admin] = await Promise.all([
  read('perf-engine.js'), read('admin-quality-center.js'), read('admin.html'),
]);

function runtime() {
  const listeners = new Map();
  const observers = new Map();
  const addEventListener = (name, fn) => {
    const list = listeners.get(name) || [];
    list.push(fn); listeners.set(name, list);
  };
  const fire = (name, event = {}) => (listeners.get(name) || []).forEach(fn => fn(event));
  const document = {
    hidden: false,
    documentElement: { dataset: {}, classList: { toggle() {} } },
    addEventListener,
  };
  const connection = { downlink: 10, effectiveType: '4g', saveData: false, addEventListener };
  const performance = {
    getEntriesByType: () => [{ responseStart: 80, domContentLoadedEventEnd: 240, loadEventEnd: 300 }],
    memory: { usedJSHeapSize: 40 * 1048576, jsHeapSizeLimit: 100 * 1048576 },
  };
  class Observer {
    constructor(callback) { this.callback = callback; }
    observe({ type }) { observers.set(type, entries => this.callback({ getEntries: () => Array.isArray(entries) ? entries : [entries] })); }
  }
  class CustomEvent { constructor(type, init = {}) { this.type = type; this.detail = init.detail; } }
  const window = { addEventListener, dispatchEvent() {}, ZestFlags: null, PerformanceObserver: Observer };
  const context = {
    window, navigator: { connection, deviceMemory: 8, hardwareConcurrency: 8 }, document,
    performance, PerformanceObserver: Observer, CustomEvent, URLSearchParams,
    location: { search: '' }, matchMedia: () => ({ matches: false }),
    addEventListener, dispatchEvent() {}, setTimeout, clearTimeout, Date, Math,
    console, Map, Number, Object, Array,
  };
  vm.runInNewContext(engine, context);
  return { window, observers, fire };
}

test('performance engine reports accurate CLS session maximum and p98 interaction latency', () => {
  const { window, observers } = runtime();
  const cls = observers.get('layout-shift');
  cls({ startTime: 100, value: 0.04, hadRecentInput: false });
  cls({ startTime: 500, value: 0.04, hadRecentInput: false });
  cls({ startTime: 1700, value: 0.02, hadRecentInput: false });
  const event = observers.get('event');
  event({ interactionId: 1, duration: 80 });
  event({ interactionId: 2, duration: 260 });
  const snapshot = window.ZestPerf.snapshot();
  assert.equal(snapshot.metrics.cls, 0.08);
  assert.equal(snapshot.metrics.inp, 260);
  assert.equal(snapshot.metrics.navigation.responseStart, 80);
  assert.equal(snapshot.metrics.memory.usedMB, 40);
});

test('performance engine counts long tasks, slow resources, script errors and rejections without storing URLs', () => {
  const { window, observers, fire } = runtime();
  observers.get('longtask')({ duration: 150 });
  observers.get('resource')({ duration: 2400, transferSize: 1200, name: 'https://example.test/private-path' });
  fire('error', { message: 'script failed', error: new Error('failed') });
  fire('error', { target: { src: 'private-resource-url' } });
  fire('unhandledrejection', { reason: new Error('rejected') });
  const snapshot = window.ZestPerf.snapshot();
  assert.equal(snapshot.metrics.longTasks, 1);
  assert.equal(snapshot.metrics.totalLongTaskMs, 150);
  assert.equal(snapshot.metrics.slowResources, 1);
  assert.equal(snapshot.metrics.jsErrors, 1);
  assert.equal(snapshot.metrics.resourceErrors, 1);
  assert.equal(snapshot.metrics.unhandledRejections, 1);
  assert.equal(JSON.stringify(snapshot).includes('private-path'), false);
  assert.equal(snapshot.health.status, 'attention');
});

test('admin quality center uses bounded API probes and exposes reliability metrics', () => {
  assert.match(quality, /AbortController/);
  assert.match(quality, /setTimeout\(\(\) => controller\.abort\(\), 5000\)/);
  assert.match(quality, /Promise\.allSettled/);
  for (const key of ['totalLongTaskMs', 'jsErrors', 'unhandledRejections', 'resourceErrors', 'slowResources', 'memory']) {
    assert.ok(quality.includes(key), `missing reliability metric ${key}`);
  }
  assert.match(admin, /perf-engine\.js\?v=\d+/);
});
