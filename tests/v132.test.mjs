// v132: push alerts filtered by phone model, /latest?device=, the /ota updater list, and the changelog page.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import worker from '../zestest/index.js';
import { releaseModels, normDevice, fitsDevice } from '../zestest/devices.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = () => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW });
let n = 0;
const call = (env, path, { method = 'GET', auth, body } = {}) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
  method, headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': '10.1.0.' + (++n % 250), ...(body ? { 'Content-Type': 'application/json' } : {}) },
  body: body ? JSON.stringify(body) : undefined }), env, { waitUntil() {} });
const owner = async (env) => (await (await call(env, '/admin/session', { method: 'POST', auth: PW })).json()).token;
const rel = (env, t, name, extra = {}) => call(env, '/admin/releases', { method: 'POST', auth: t, body: { name, info: 'Android 15', url: 'https://example.com/files/' + name.replace(/\W+/g, '-') + '.zip', ...extra } }).then((r) => r.json());
const SUB = (i, extra = {}) => ({ endpoint: 'https://fcm.googleapis.com/fcm/send/dev' + i, keys: { p256dh: 'k'.repeat(87), auth: 'a'.repeat(22) }, ...extra });

test('devices: models are read from the name/info, a leading V is a version, not a phone', () => {
  assert.deepEqual(releaseModels({ name: 'ProjectZesT v130 SM-A235F', info: 'a236b' }), ['A235F', 'A236B']);
  assert.deepEqual(releaseModels({ name: 'ProjectZesT v130', info: 'Android 15' }), [], 'v130 is a version');
  assert.equal(normDevice('sm-a235f'), 'A235F');
  assert.equal(normDevice('v130'), '');
  assert.equal(normDevice('<script>'), '');
  assert.ok(fitsDevice({ name: 'x', info: '' }, 'A235F'), 'a build that names no model is for everybody');
  assert.ok(fitsDevice({ name: 'SM-A235F build' }, 'A235F'));
  assert.ok(!fitsDevice({ name: 'SM-A235F build' }, 'S901B'));
  assert.ok(fitsDevice({ name: 'SM-A235F build' }, ''), 'no phone chosen = everything');
});

test('/push/sub: the phone model is stored, kept when not sent, cleared with an empty value', async () => {
  const env = mk();
  const rec = () => JSON.parse([...env.ZEST.m.entries()].find(([k]) => k.startsWith('sub:'))[1].value);
  await call(env, '/push/sub', { method: 'POST', body: SUB(1, { device: 'sm-a235f' }) });
  assert.equal(rec().device, 'A235F');
  await call(env, '/push/sub', { method: 'POST', body: SUB(1) });
  assert.equal(rec().device, 'A235F', 'not sent = kept');
  await call(env, '/push/sub', { method: 'POST', body: SUB(1, { device: 'junk!!' }) });
  assert.equal(rec().device, '', 'a bad value clears it instead of being stored');
});

test('/admin/notify: a build for one phone is not sent to people with another phone', async (tt) => {
  const env = mk(), t = await owner(env);
  const sent = [];
  tt.mock.method(globalThis, 'fetch', async (url) => { sent.push(String(url)); return new Response(null, { status: 201 }); });
  await call(env, '/push/sub', { method: 'POST', body: SUB(1, { device: 'A235F' }) });
  await call(env, '/push/sub', { method: 'POST', body: SUB(2, { device: 'S901B' }) });
  await call(env, '/push/sub', { method: 'POST', body: SUB(3) });
  const a = await rel(env, t, 'ProjectZesT 1.0 SM-A235F');
  const go = async (body) => { sent.length = 0; return { r: await (await call(env, '/admin/notify', { method: 'POST', auth: t, body })).json(), to: [...sent] }; };
  let x = await go({ release: a.id });
  assert.equal(x.r.sent, 2); assert.equal(x.r.skipped, 1);
  assert.ok(!x.to.some((u) => u.endsWith('dev2')), 'the S901B phone got nothing');
  x = await go({});
  assert.equal(x.r.sent, 2, 'no release id = the newest build');
  x = await go({ topic: 'news' });
  assert.equal(x.r.sent, 3, 'announcements are not filtered by phone');
  await new Promise((ok) => setTimeout(ok, 5));
  await rel(env, t, 'ProjectZesT 1.1', { name: 'ProjectZesT 1.1' }); // names no model: for everybody
  x = await go({});
  assert.equal(x.r.sent, 3); assert.equal(x.r.skipped, 0);
  x = await go({ device: 'S901B' });
  assert.equal(x.r.sent, 2, 'forced model: that phone + people who chose none');
});

test('/latest?device= and /latest?sub= answer with the newest build for that phone', async () => {
  const env = mk(), t = await owner(env);
  await rel(env, t, 'ProjectZesT A 1.0 SM-A235F');
  await new Promise((ok) => setTimeout(ok, 5));
  await rel(env, t, 'ProjectZesT S 1.0 SM-S901B');
  const get = async (q) => (await (await call(env, '/latest' + q)).json()).name;
  assert.match(await get(''), /S 1\.0/);
  assert.match(await get('?device=A235F'), /A 1\.0/);
  assert.match(await get('?device=sm-s901b'), /S 1\.0/);
  await call(env, '/push/sub', { method: 'POST', body: SUB(7, { device: 'A235F' }) });
  const key = [...env.ZEST.m.keys()].find((k) => k.startsWith('sub:')).slice(4);
  assert.match(await get('?sub=' + key), /A 1\.0/, 'the service worker asks with its subscription key');
  assert.match(await get('?device=A235F'), /A 1\.0/, 'a per-phone answer is not taken from the shared cache');
});

test('/ota/<model>: LineageOS updater format, only builds for that phone', async () => {
  const env = mk(), t = await owner(env);
  await rel(env, t, 'ProjectZesT A 1.0 SM-A235F', { sha256: 'b'.repeat(64), size: 3e9 });
  await rel(env, t, 'ProjectZesT S 1.0 SM-S901B');
  assert.equal((await call(env, '/ota/nonsense!')).status, 404);
  assert.equal((await call(env, '/ota/V130')).status, 400);
  const j = await (await call(env, '/ota/A235F.json')).json();
  assert.equal(j.response.length, 1);
  const e = j.response[0];
  assert.equal(e.version, 'ProjectZesT A 1.0 SM-A235F');
  assert.equal(e.size, 3e9); assert.equal(e.id, 'b'.repeat(64)); assert.equal(e.romtype, 'stable');
  assert.equal(e.filename, 'ProjectZesT-A-1-0-SM-A235F.zip');
  assert.match(e.url, /\/dl\//); assert.ok(Number.isInteger(e.datetime) && e.datetime > 1.7e9);
  assert.equal((await (await call(env, '/ota/A235F')).json()).response.length, 1, 'works without .json too');
});

test('changelog page: loads its script, is linked from the download page, and is in the sitemap', () => {
  const h = readFileSync(join(root, 'changelog.html'), 'utf8');
  assert.match(h, /<script src="changelog\.js\?v=\d+"><\/script>/);
  assert.match(h, /id="rels"/);
  assert.match(readFileSync(join(root, 'download.html'), 'utf8'), /href="changelog\.html"/);
  assert.match(readFileSync(join(root, 'sitemap.xml'), 'utf8'), /changelog\.html/);
  assert.doesNotMatch(readFileSync(join(root, 'changelog.js'), 'utf8'), /innerHTML/, 'release text goes in with textContent');
});

test('?lang=xx opens the site in that language, only for languages the site has', () => {
  const l = readFileSync(join(root, 'lang.js'), 'utf8'), b = readFileSync(join(root, 'boot.js'), 'utf8');
  for (const s of [l, b]) assert.match(s, /\(en\|ar\|de\|es\|fa\|hi\|id\|pt\|vi\)/);
});

// ---------- changelog.js in a tiny fake DOM (no browser) ----------
import vm from 'node:vm';
class Node {
  constructor(tag) { this.tag = tag; this.kids = []; this.own = ''; this.attrs = {}; this.on = {}; this.className = ''; this.hidden = false; this.value = ''; this.id = ''; }
  set textContent(v) { this.own = String(v); this.kids = []; }
  get textContent() { return this.own + this.kids.map((k) => k.textContent).join(''); }
  append(...a) { for (const c of a) this.kids.push(typeof c === 'string' ? Object.assign(new Node('#text'), { own: c }) : c); }
  appendChild(c) { this.kids.push(c); return c; }
  replaceChildren(...a) { this.kids = []; this.append(...a); }
  setAttribute(k, v) { this.attrs[k] = v; }
  scrollIntoView() { this.scrolled = true; }
  addEventListener() { }
  find(pred, out = []) { if (pred(this)) out.push(this); this.kids.forEach((k) => k.find(pred, out)); return out; }
}
async function changelog(data, { hash = '', ok = true } = {}) {
  const box = new Node('div'), handlers = {};
  const document = {
    documentElement: { lang: 'en' }, getElementById: (id) => (id === 'rels' ? box : box.find((n) => n.id === id)[0] || null),
    createElement: (t) => new Node(t), addEventListener: (t, f) => { (handlers[t] ||= []).push(f); }, dispatchEvent() {},
  };
  const ctx = vm.createContext({
    document, SUGGEST_URL: 'https://api.test/', URL, Date, Intl, Number, Math, Set, Promise, setTimeout, decodeURIComponent, CustomEvent: class { },
    fetch: async () => ({ ok, json: async () => data }), localStorage: { getItem: () => null, setItem() {} },
    location: { origin: 'https://site.test', pathname: '/changelog.html', hash }, navigator: { clipboard: { writeText: async () => {} } },
    zt: (k) => k,
  });
  vm.runInContext(readFileSync(join(root, 'changelog.js'), 'utf8'), ctx);
  await new Promise((r) => setTimeout(r, 5));
  return { box, handlers };
}
const R = (o) => ({ id: 'abc1', name: 'ZestROM 1.0', url: 'https://dl.test/a.zip', info: 'SM-A235F', size: 2.5e9, date: Date.now() - 864e5, dl: 1500, sha256: 'c'.repeat(64), changelog: '- fixed <b>x</b>', ...o });

test('changelog.js: one card per build with size, SHA256, notes as plain text and a permalink id', async () => {
  const { box } = await changelog([R(), R({ id: 'abc2', name: 'ZestROM 0.9', sha256: '', changelog: '' })]);
  const cards = box.find((n) => n.className === 'card rel');
  assert.equal(cards.length, 2);
  assert.equal(cards[0].id, 'r-abc1');
  assert.match(cards[0].textContent, /2\.50 GB/);
  assert.match(cards[0].textContent, /c{64}/);
  assert.match(cards[0].textContent, /<b>x<\/b>/, 'notes are text, never HTML');
  assert.doesNotMatch(cards[1].textContent, /SHA256/);
  assert.doesNotMatch(box.textContent, /Could not load/);
});

test('changelog.js: a shared #r-<id> link scrolls to its build, an error offers a retry, a V-version is not a phone', async () => {
  const { box } = await changelog([R(), R({ id: 'abc2', name: 'ZestROM v130', info: '' })], { hash: '#r-abc2' });
  assert.ok(box.find((n) => n.id === 'r-abc2')[0].scrolled);
  assert.equal(box.find((n) => n.tag === 'select').length, 0, 'one real model = no device picker needed');
  const bad = await changelog([], { ok: false });
  assert.match(bad.box.textContent, /Could not load the list/);
});

test('changelog.js: notes become headings, lists and paragraphs; the SHA256 row has ready check commands', async () => {
  const { box } = await changelog([R({ file: 'ZestROM-1.0.zip', changelog: 'New:\n- Live Blur <i>\n- Dock\n\nFixed:\n- Bluetooth\nFirmware base: A235FXXU1' })]);
  const notes = box.find((n) => n.className === 'notes')[0];
  assert.deepEqual(notes.find((n) => n.tag === 'h3').map((n) => n.textContent), ['New', 'Fixed']);
  assert.deepEqual(notes.find((n) => n.tag === 'li').map((n) => n.textContent), ['Live Blur <i>', 'Dock', 'Bluetooth']);
  assert.equal(notes.find((n) => n.tag === 'p')[0].textContent, 'Firmware base: A235FXXU1');
  const btns = box.find((n) => n.className === 'btn').map((n) => n.textContent);
  assert.ok(btns.includes('Windows') && btns.includes('Linux / Mac'));
  const bad = await changelog([R({ file: 'a";rm -rf /' })]);
  assert.ok(bad.box.find((n) => n.className === 'btn').length >= 2, 'a strange file name falls back to file.zip instead of being pasted into a command');
});

