// Things that quietly rot: the CHANGELOG falling behind the version, a new text nobody translated, a missing ETag,
// and the daily suggestion cap.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import worker from '../zestest/index.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const read = (f) => readFileSync(join(root, f), 'utf8');
const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = () => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW });
const ctx = { waitUntil() {} };
let ipN = 0;
const call = (env, path, { method = 'GET', auth, body, ip, headers = {} } = {}) =>
  worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
    method, redirect: 'manual',
    headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': ip || '10.8.0.' + (++ipN), ...(body ? { 'Content-Type': 'application/json' } : {}), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
const owner = async (env) => (await (await call(env, '/admin/session', { method: 'POST', auth: PW })).json()).token;

// ---------- CHANGELOG ----------
test('CHANGELOG: the newest entry is the version that is live (?v= number)', () => {
  const site = /\?v=(\d+)/.exec(read('index.html'))[1];
  const top = /^## v(\d+)/m.exec(read('CHANGELOG.md'));
  assert.ok(top, 'CHANGELOG.md has no "## vNNN" heading');
  assert.equal(top[1], site, `CHANGELOG tops out at v${top[1]} but the site is v${site}: add an entry`);
});

test('CHANGELOG: version headings go from newest to oldest, without repeats', () => {
  const v = [...read('CHANGELOG.md').matchAll(/^## v(\d+)/gm)].map((m) => +m[1]);
  for (let i = 1; i < v.length; i++) assert.ok(v[i] < v[i - 1], `v${v[i]} is listed after v${v[i - 1]}`);
});

// ---------- translations ----------
const LANGS = readdirSync(join(root, 'i18n')).filter((f) => f.endsWith('.json')).map((f) => [f, JSON.parse(read('i18n/' + f))]);

// texts that scripts put on the page by themselves (lang.js cannot see them in the HTML), keyed by file
const keysOf = {
  'roms.js': () => [...read('roms.js').matchAll(/\btr\('((?:[^'\\]|\\.)*)'\)/g)].map((m) => m[1].replace(/\\'/g, "'")),
  'suggest.js': () => [...read('suggest.js').matchAll(/<span data-s="[a-z]+" hidden>([^<]+)<\/span>/g)].map((m) => m[1]),
};

for (const [file, get] of Object.entries(keysOf)) {
  test(`i18n: every text ${file} shows has a translation in all ${LANGS.length} languages`, () => {
    const keys = get();
    assert.ok(keys.length >= 3, `found only ${keys.length} texts in ${file}: has the code changed shape?`);
    const missing = [];
    for (const [lang, dict] of LANGS) for (const k of keys) if (!dict[k]) missing.push(`${lang}: "${k}"`);
    assert.deepEqual(missing, [], 'add these to i18n/<lang>.json');
  });
}

// ---------- ETag on the other public GETs ----------
test('/site and /latest also answer 304 to If-None-Match', async () => {
  const env = mk(), t = await owner(env);
  await call(env, '/admin/releases', { method: 'POST', auth: t, body: { name: 'ProjectZesT 1.0', info: 'Android 15', url: 'https://example.com/zest.zip', changelog: '- x' } });
  for (const path of ['/site', '/latest']) {
    const a = await call(env, path), tag = a.headers.get('ETag');
    assert.equal(a.status, 200, path);
    assert.match(tag, /^"[0-9a-f]{24}"$/, path + ' has an ETag');
    assert.equal((await call(env, path, { headers: { 'If-None-Match': tag } })).status, 304, path);
    assert.equal((await call(env, path, { headers: { 'If-None-Match': '"nope"' } })).status, 200, path);
  }
});

// ---------- suggestion limits ----------
test('suggestions: one IP gets 10 a day, then 429 with Retry-After; another IP is not affected', async () => {
  const env = mk();
  const real = Date.now;
  let now = real();
  Date.now = () => now; // the minute limit and the daily limit both read this clock
  try {
    const post = (ip, n) => call(env, '/', { method: 'POST', ip, body: { text: 'suggestion number ' + n } });
    let ok = 0, last;
    for (let i = 0; i < 12; i++) {
      last = await post('7.7.7.7', i);
      if (last.status === 200) ok++;
      now += 61e3; // past the one-a-minute limit, so only the daily ceiling can stop it
    }
    assert.equal(ok, 10, 'exactly 10 are accepted');
    assert.equal(last.status, 429);
    assert.equal(last.headers.get('Retry-After'), '86400');
    assert.equal((await last.json()).error, 'daily limit');
    assert.equal((await post('8.8.8.8', 99)).status, 200, 'a different IP can still send');
  } finally { Date.now = real; }
});
