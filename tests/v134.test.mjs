// v134: "Last updated" on the install page, the Changelog shortcut, a useful 404, the monthly i18n limit, and ?ref= download sources.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync, cpSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { execFile, execFileSync, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import worker from '../zestest/index.js';
import { normRef, refKey, monthOf } from '../zestest/refs.js';
import { fakeKV } from './fake-kv.mjs';
import { fakeRL } from './fake-do.mjs';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const read = (f) => readFileSync(join(root, f), 'utf8');

test('install page: "Last updated" is a real date that is not in the future', () => {
  const m = /<time id="updated" datetime="(\d{4}-\d{2}-\d{2})">([^<]+)<\/time>/.exec(read('install.html'));
  assert.ok(m, 'the <time id="updated"> element is missing');
  const d = new Date(m[1] + 'T12:00:00Z');
  assert.ok(!isNaN(d) && d <= new Date(Date.now() + 864e5), 'bad or future date ' + m[1]);
  assert.match(read('install.js'), /getElementById\('updated'\)/);
});

test('build.py: the date only moves when install.html itself changes', () => {
  const py = `
import sys, pathlib, shutil, tempfile, json, re
sys.path.insert(0, ${JSON.stringify(join(root, 'tools'))})
import build
tmp = pathlib.Path(tempfile.mkdtemp())
(tmp / 'install.html').write_text('<main>a <script src="x.js?v=1"></script><time id="updated" datetime="2020-01-01">January 1, 2020</time></main>')
build.root = tmp; build.MANIFEST = tmp / '.build-hashes.json'
s1 = build.stamp_install()
(tmp / 'install.html').write_text((tmp / 'install.html').read_text().replace('?v=1', '?v=2'))   # a version bump only
s2 = build.stamp_install()
assert s1['date'] == s2['date'], 'a ?v= bump must not look like an edit'
build.MANIFEST.write_text(json.dumps({'install': {'hash': s1['hash'], 'date': '2021-05-05'}}))
(tmp / 'install.html').write_text((tmp / 'install.html').read_text())  # unchanged content
assert build.stamp_install()['date'] == '2021-05-05', 'unchanged page keeps its old date'
(tmp / 'install.html').write_text((tmp / 'install.html').read_text().replace('<main>a', '<main>b'))
assert build.stamp_install()['date'] != '2021-05-05', 'an edit stamps a new date'
assert 'May 5' not in (tmp / 'install.html').read_text()
print('ok')`;
  assert.match(execFileSync('python3', ['-I', '-c', py], { encoding: 'utf8' }), /ok/);
});

test('manifest: a Changelog shortcut that points at a real page', () => {
  const m = JSON.parse(read('manifest.webmanifest'));
  const s = m.shortcuts.find((x) => x.name === 'Changelog');
  assert.ok(s, 'no Changelog shortcut');
  assert.ok(existsSync(join(root, s.url.replace(/^\.\//, ''))), s.url);
  assert.ok(m.shortcuts.length <= 4, 'Android shows about 4 shortcuts');
});

test('404 page: links to home, download, install, changelog and Telegram', () => {
  const h = read('404.html');
  for (const p of ['/index.html', '/download.html', '/install.html', '/changelog.html']) {
    assert.ok(h.includes(`href="${p}"`), p);
    assert.ok(existsSync(join(root, p.slice(1))), p + ' is missing');
  }
  assert.match(h, /href="https:\/\/t\.me\/[^"]+" target="_blank" rel="noopener"/);
});

test('i18n limit: 65% now, 2 points lower every month, with the date faked through ZEST_TODAY', () => {
  const run = (today, env = {}) => spawnSync('python3', ['-I', join(root, 'tools', 'check.py')], { cwd: root, encoding: 'utf8', env: { ...process.env, ZEST_TODAY: today, ...env } });
  const a = run('2026-12-05');
  assert.match(a.stdout, /limit this month 65% missing \(next month 63%\)/);
  assert.equal(a.status, 0, a.stdout + a.stderr);
  assert.match(run('2027-06-10').stdout, /limit this month 53%/);
  assert.match(run('2040-01-01').stdout, /limit this month 30%/, 'there is a floor');
  // the real languages can be fully translated, so test the failing case on a copy of the project where one language is mostly empty
  const tmp = mkdtempSync(join(tmpdir(), 'zest-i18n-'));
  try {
    cpSync(root, tmp, { recursive: true, filter: (src) => !/[\\/](node_modules|\.git)([\\/]|$)/.test(src) });
    const pt = JSON.parse(read('i18n/pt.json'));
    writeFileSync(join(tmp, 'i18n', 'pt.json'), JSON.stringify(Object.fromEntries(Object.entries(pt).slice(0, 126))));
    execFileSync('python3', [join(tmp, 'tools', 'build.py'), '--bump'], { cwd: tmp });
    const runTmp = (env = {}) => spawnSync('python3', ['-I', join(tmp, 'tools', 'check.py')], { cwd: tmp, encoding: 'utf8', env: { ...process.env, ZEST_TODAY: '2027-12-01', ...env } });
    const late = runTmp();
    assert.notEqual(late.status, 0, 'a language that never gets translated fails once the limit has dropped');
    assert.match(late.stdout, /lacks \d+% of the texts \(limit 41%/);
    assert.equal(runTmp({ I18N_MAX_MISSING: '100' }).status, 0, 'the variable still overrides the schedule');
  } finally {
    rmSync(tmp, { recursive: true, force: true });
  }
});

// ---------- download sources ----------
const ORIGIN = 'https://projectzest.velytz.workers.dev', PW = 'pw-for-tests';
const mk = () => ({ ZEST: fakeKV(), RL: fakeRL(), ADMIN_PASSWORD: PW });
const call = (env, path, { method = 'GET', auth, body, ip } = {}) => worker.fetch(new Request('https://zestest.velytz.workers.dev' + path, {
  method, redirect: 'manual', headers: { ...(auth ? { Authorization: 'Bearer ' + auth } : {}), Origin: ORIGIN, 'CF-Connecting-IP': ip || '10.2.0.1', ...(body ? { 'Content-Type': 'application/json' } : {}) },
  body: body ? JSON.stringify(body) : undefined }), env, { waitUntil() {} });

test('refs: only known names are counted under their own name', () => {
  assert.equal(normRef('Telegram'), 'telegram');
  assert.equal(normRef(''), 'direct'); assert.equal(normRef(null), 'direct');
  assert.equal(normRef('evil'.repeat(50)), 'other');
  assert.equal(refKey('2026-12', 'site'), 'dlref:2026-12:site');
  assert.match(monthOf(), /^\d{4}-\d{2}$/);
});

test('/dl/<id>?ref=: counted by source once per IP, read from /admin/dl-refs', async () => {
  const env = mk();
  const t = (await (await call(env, '/admin/session', { method: 'POST', auth: PW, ip: '1.1.1.1' })).json()).token;
  const r = await (await call(env, '/admin/releases', { method: 'POST', auth: t, body: { name: 'ProjectZesT 1', url: 'https://example.com/a.zip' } })).json();
  const dl = (q, ip) => call(env, `/dl/${r.id}${q}`, { ip });
  assert.equal((await dl('?ref=telegram', '3.3.3.3')).status, 302, 'the redirect still works with a ref');
  assert.equal((await dl('?ref=telegram', '3.3.3.3')).headers.get('Location'), 'https://example.com/a.zip');
  await dl('?ref=telegram', '3.3.3.3');                 // same IP again: not counted twice
  await dl('?ref=telegram', '4.4.4.4');
  await dl('?ref=site', '5.5.5.5');
  await dl('?ref=whatever', '6.6.6.6');
  await dl('', '7.7.7.7');
  const j = await (await call(env, '/admin/dl-refs', { auth: t })).json();
  assert.equal(j.months.length, 3);
  assert.equal(j.totals.telegram, 2); assert.equal(j.totals.site, 1); assert.equal(j.totals.other, 1); assert.equal(j.totals.direct, 1);
  assert.equal(j.counts[monthOf()].telegram, 2);
  assert.equal((await call(env, '/admin/dl-refs')).status, 401, 'owner only');
  const roms = await (await call(env, '/roms')).json();
  assert.equal(roms[0].dl, 5, 'the per-release counter is unchanged');
});

test('links we publish carry ?ref=: the bot says telegram, the site says site', () => {
  for (const f of ['zestest/parts/bot/releases.js', 'zestest/parts/bot/panel.js', 'zestest/parts/bot/extras.js'])
    assert.match(read(f), /'\/dl\/' \+ r\.id \+ '\?ref=telegram'/, f);
  for (const f of ['roms.js', 'changelog.js']) assert.match(read(f), /searchParams\.set\('ref','site'\)/, f);
});

// ---------- tools/smoke.py against a local fake site + Worker ----------
import http from 'node:http';
import { once } from 'node:events';
const serve = async (handler) => { const s = http.createServer(handler); s.listen(0, '127.0.0.1'); await once(s, 'listening'); return s; };
const base = (s) => 'http://127.0.0.1:' + s.address().port;
// async on purpose: spawnSync would block this process while the fake servers above have to answer
const smoke = (site, api, ...more) => new Promise((done) => execFile('python3', ['-I', join(root, 'tools', 'smoke.py'), site, api, ...more], { encoding: 'utf8' },
  (err, stdout, stderr) => done({ status: err ? err.code : 0, stdout, stderr })));
const fakeSite = (req, res) => {
  const hdr = { 'X-Content-Type-Options': 'nosniff', 'Content-Security-Policy': "default-src 'self'", 'Strict-Transport-Security': 'max-age=1' };
  if (/zest$/.test(req.url)) return res.writeHead(404, hdr).end('<html>Changelog</html>');
  res.writeHead(200, hdr).end('<html></html>');
};
const fakeApi = (good) => (req, res) => {
  const j = (o, c = 200) => res.writeHead(c, { 'Content-Type': 'application/json' }).end(JSON.stringify(o));
  const u = new URL(req.url, 'http://x');
  if (u.pathname === '/roms') return j([{ name: 'ZestROM', url: 'https://example.com/a.zip', date: 1, sha256: good ? 'a'.repeat(64) : '' }]);
  if (u.pathname === '/latest') return j({ name: 'ZestROM' });
  if (u.pathname === '/ota/V130') return j({ error: 'bad device' }, 400);
  if (u.pathname.startsWith('/ota/')) return j({ response: [{ datetime: 1, filename: 'a.zip', id: 'x', romtype: 'stable', size: 1, url: 'https://x/dl/1', version: 'v' }] });
  res.writeHead(404).end();
};

test('tools/smoke.py: passes on a healthy site and Worker, fails with a clear line when something is missing', async () => {
  const site = await serve(fakeSite), good = await serve(fakeApi(true)), bad = await serve(fakeApi(false));
  try {
    const ok = await smoke(base(site), base(good));
    assert.equal(ok.status, 0, ok.stdout + ok.stderr);
    assert.match(ok.stdout, /✅ api \/ota\/A235F is a list/);
    assert.match(ok.stdout, /all good/);
    const no = await smoke(base(site), base(bad));
    assert.equal(no.status, 1);
    assert.match(no.stdout, /❌ latest build has a SHA256/);
    const down = await smoke('http://127.0.0.1:1', base(good));
    assert.equal(down.status, 1, 'a site that does not answer is a failure');
  } finally { for (const server of [site, good, bad]) { server.closeAllConnections?.(); server.close(); } }
});

test('CI: translation policy remains, and production deploy requires explicit manual approval', () => {
  const y = read('.github/workflows/ci.yml');
  assert.match(y, /I18N_MAX_MISSING: \$\{\{ github\.event_name == 'push' && '100' \|\| '' \}\}/);
  assert.match(y, /continue-on-error: \$\{\{ github\.event_name == 'push' \}\}/);
  assert.match(y, /workflow_dispatch:[\s\S]*deploy_production:[\s\S]*type: boolean/);
  assert.match(y, /if: github\.event_name == 'workflow_dispatch' && inputs\.deploy_production == true/);
  assert.doesNotMatch(y, /if: github\.event_name == 'push' && github\.ref == 'refs\/heads\/main'/);
});

// ---------- v135 follow-ups ----------
test('/roms includes the real file name; privacy page names the phone model and the source counters; smoke runs daily', async () => {
  const env = mk();
  const t = (await (await call(env, '/admin/session', { method: 'POST', auth: PW, ip: '1.1.1.1' })).json()).token;
  await call(env, '/admin/releases', { method: 'POST', auth: t, body: { name: 'ProjectZesT 1', url: 'https://example.com/dir/Zest-1.0.zip' } });
  assert.equal((await (await call(env, '/roms')).json())[0].file, 'Zest-1.0.zip');
  const p = read('privacy.html');
  assert.match(p, /موديل موبايلك/); assert.match(p, /عدّاد شهري لكل مصدر/);
  assert.match(read('.github/workflows/smoke.yml'), /cron: '30 5 \* \* \*'[\s\S]*tools\/smoke\.py/);
  assert.match(read('admin-lang.js'), /f_log_ph:\["New:/);
});

test('/ota: builds named beta/alpha/rc/test are only listed with ?channel=beta, and say romtype beta', async () => {
  const env = mk();
  const t = (await (await call(env, '/admin/session', { method: 'POST', auth: PW, ip: '1.1.1.1' })).json()).token;
  const add = (name) => call(env, '/admin/releases', { method: 'POST', auth: t, body: { name, url: 'https://example.com/' + name.replace(/\W/g, '') + '.zip' } });
  await add('ProjectZesT 1.0 SM-A235F'); await new Promise((r) => setTimeout(r, 5)); await add('ProjectZesT 1.1 Beta SM-A235F');
  const names = async (q) => (await (await call(env, '/ota/A235F' + q)).json()).response.map((e) => e.romtype + ':' + e.version);
  assert.deepEqual(await names(''), ['stable:ProjectZesT 1.0 SM-A235F']);
  assert.deepEqual(await names('?channel=beta'), ['beta:ProjectZesT 1.1 Beta SM-A235F', 'stable:ProjectZesT 1.0 SM-A235F']);
  const { releaseChannel } = await import('../zestest/devices.js');
  assert.equal(releaseChannel({ name: 'Zest rc2' }), 'beta'); assert.equal(releaseChannel({ name: 'Zest Latest' }), 'stable');
  assert.equal(releaseChannel({ name: 'Contest winner' }), 'stable', 'whole words only');
});

test('v138: print styles, the Changelog social image, back-to-top and the "report this build" button', () => {
  assert.match(read('install.css'), /@media print\{[\s\S]*\.zbn[\s\S]*display:none!important/);
  assert.match(read('install.js'), /beforeprint[\s\S]*d\.open=true[\s\S]*afterprint/);
  const h = read('changelog.html');
  assert.equal((h.match(/og-changelog\.jpg/g) || []).length, 2, 'og:image and twitter:image');
  assert.ok(existsSync(join(root, 'og-changelog.jpg')));
  assert.match(h, /id="totop"[^>]*hidden/);
  assert.match(h, /rel="alternate" type="application\/rss\+xml"/, 'the feed is announced to readers');
  const j = read('changelog.js');
  assert.match(j, /scrollY<700/); assert.match(j, /https:\/\/t\.me\/solstice081/);
  assert.match(j, /'Problem with '\+\(v\.name\|\|'ROM'\)/, 'the copied message names the build');
});
