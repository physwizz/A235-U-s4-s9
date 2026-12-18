// roms.js: the "ROM versions" pop-up. It runs inside a tiny fake DOM (no browser, no extra packages), so the whole
// click -> fetch -> render path is exercised. A ReferenceError anywhere in the render turns into "Could not load the list".
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import vm from 'node:vm';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const SRC = readFileSync(join(root, 'roms.js'), 'utf8');

class Node {
  constructor(tag) { this.tag = tag; this.kids = []; this.own = ''; this.attrs = {}; this.on = {}; this.className = ''; this.hidden = false; this.value = ''; this.style = {}; }
  set textContent(v) { this.own = String(v); this.kids = []; }
  get textContent() { return this.own + this.kids.map((k) => k.textContent).join(''); }
  append(...a) { for (const c of a) this.kids.push(typeof c === 'string' ? Object.assign(new Node('#text'), { own: c }) : c); }
  appendChild(c) { this.kids.push(c); return c; }
  replaceChildren(...a) { this.kids = []; this.append(...a); }
  setAttribute(k, v) { this.attrs[k] = v; }
  addEventListener(t, f) { (this.on[t] ||= []).push(f); }
  showModal() { this.open = true; }
  close() { this.open = false; }
  fire(t, ev = {}) { return Promise.all((this.on[t] || []).map((f) => f({ target: this, ...ev }))); }
  find(pred, out = []) { if (pred(this)) out.push(this); this.kids.forEach((k) => k.find(pred, out)); return out; }
}

// opts.dict: what zt() should answer (a stand-in for lang.js); opts.fetch: the Worker's answer
async function setup({ lang = 'en', dict = {}, fetchImpl }) {
  const img = new Node('img'), body = new Node('body'), store = {};
  const document = {
    documentElement: { lang }, body,
    createElement: (t) => new Node(t),
    querySelector: (s) => (s.startsWith('img[') ? img : null),
  };
  const ctx = vm.createContext({
    document, SUGGEST_URL: 'https://api.test/', fetch: fetchImpl, URL, Date, Intl, Number, Math, Set, Promise, setTimeout,
    localStorage: { getItem: (k) => store[k] ?? null, setItem: (k, v) => { store[k] = String(v); } },
    navigator: { clipboard: { writeText: async () => {} } },
    self: { ZEST_CFG: { DEVICE: 'A235F' } },
    zt: (k) => dict[k] || k,
  });
  vm.runInContext(SRC, ctx);
  const dialog = body.kids[0];
  await img.fire('click');
  return { dialog, img, store };
}

const rel = (over) => ({ name: 'ZestROM 1.0', url: 'https://dl.test/a.zip', info: 'SM-A235F stable', size: 120e6, date: Date.now() - 864e5, dl: 1234, sha256: 'a'.repeat(64), changelog: 'Fixed stuff', ...over });
const ok = (data) => async () => ({ ok: true, json: async () => data });

test('roms: a release with a size renders in the list (size is read after it is defined)', async () => {
  const { dialog } = await setup({ fetchImpl: ok([rel()]) });
  const items = dialog.find((n) => n.className === 'rom-item');
  assert.equal(items.length, 1, 'the release must be listed');
  const text = items[0].textContent;
  assert.match(text, /ZestROM 1\.0/);
  assert.match(text, /120 MB/, 'size is shown');
  assert.match(text, /1,234/, 'download count is shown');
  assert.doesNotMatch(dialog.textContent, /Could not load the list/);
});

test('roms: a release without size / date / downloads still renders', async () => {
  const { dialog } = await setup({ fetchImpl: ok([rel({ size: undefined, date: undefined, dl: undefined, sha256: '', changelog: '' })]) });
  assert.equal(dialog.find((n) => n.className === 'rom-item').length, 1);
});

test('roms: the newest release made in the last 14 days gets the "New" badge', async () => {
  const { dialog } = await setup({ fetchImpl: ok([rel(), rel({ name: 'Old', date: Date.now() - 40 * 864e5 })]) });
  assert.equal(dialog.find((n) => n.className === 'nb').length, 1);
});

test('roms: a failed request shows the error text and a retry button', async () => {
  const { dialog } = await setup({ fetchImpl: async () => ({ ok: false }) });
  assert.match(dialog.textContent, /Could not load the list/);
  assert.equal(dialog.find((n) => n.tag === 'button' && n.textContent === 'Try again').length, 1);
});

test('roms: no releases yet -> "No versions yet."', async () => {
  const { dialog } = await setup({ fetchImpl: ok([]) });
  assert.match(dialog.textContent, /No versions yet\./);
});

test('roms: every text goes through zt(), so the other languages are translated', async () => {
  const dict = { 'ROM versions': 'Versiones de la ROM', 'Close': 'Cerrar', 'All devices': 'Todos los dispositivos', 'Copy link': 'Copiar enlace', 'downloads': 'descargas', 'Download': 'Descargar' };
  const { dialog } = await setup({ lang: 'es', dict, fetchImpl: ok([rel()]) });
  const t = dialog.textContent;
  for (const v of Object.values(dict)) assert.ok(t.includes(v), 'missing translation in the pop-up: ' + v);
});

test('roms: the device list comes from ZEST_CFG.DEVICE plus the models named in the releases', async () => {
  const { dialog } = await setup({ fetchImpl: ok([rel({ name: 'X', info: 'SM-S918B build' })]) });
  const opts = dialog.find((n) => n.tag === 'option').map((o) => o.value);
  assert.deepEqual(opts, ['', 'A235F', 'S918B']);
});

test('roms: no inline style attributes are written (the copy buttons use a CSS class)', () => {
  assert.doesNotMatch(SRC, /cssText/);
});
