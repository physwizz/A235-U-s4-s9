#!/usr/bin/env python3
"""Build helper for Project Zest (run from the repo root).

  python3 tools/build.py --bump      bump the ?v= number everywhere, refresh sitemap dates, save .build-hashes.json
  python3 tools/build.py --set 120   set an explicit version
  python3 tools/build.py --check     fail if a .js/.css/i18n file changed without a bump (used by CI)
  python3 tools/build.py             only minify src/style.css (if it exists)

Run --bump after ANY change to a .js/.css/i18n file: _headers caches them for a year (immutable),
so without a new ?v= visitors keep the old file. --check is the safety net if you forget.
"""
import re, sys, json, hashlib, pathlib, subprocess, datetime

root = pathlib.Path(__file__).resolve().parent.parent
VER = re.compile(r'\?v=\d+')
MANIFEST = root / '.build-hashes.json'

def current():
    m = VER.search((root / 'index.html').read_text(encoding='utf-8'))
    return int(m.group(0)[3:]) if m else 0

def minify_css():
    src = root / 'src' / 'style.css'
    if not src.exists():
        print('no src/style.css -> skipping minify (edit style.css directly)')
        return
    css = re.sub(r'/\*.*?\*/', '', src.read_text(encoding='utf-8'), flags=re.S)
    css = re.sub(r'\s+', ' ', css)
    css = re.sub(r'\s*([{};:,>])\s*', r'\1', css).replace(';}', '}')
    (root / 'style.css').write_text(css.strip() + '\n', encoding='utf-8')
    print('style.css minified from src/style.css')


PRE_PAGES = ['./', 'index.html', 'download.html', 'supported.html', '404.html', 'offline.html', 'resilience.html']
PRE_FROM = ['index.html', 'download.html', 'supported.html', '404.html', 'offline.html', 'resilience.html']
PRE_EXTRA = ['manifest.webmanifest', 'icon-192.png']

def precache_list():
    """files cached when the service worker installs: the pages above + every local .js/.css they load.
    config.js is left out on purpose (sw.js never serves it from the cache)."""
    out = list(PRE_PAGES)
    for page in PRE_FROM:
        t = (root / page).read_text(encoding='utf-8')
        for m in re.finditer(r'(?:src|href)="/?([^":#]+\.(?:js|css)(?:\?v=\d+)?)"', t):
            u = m.group(1)
            if u.startswith('config.js') or u in out:
                continue
            out.append(u)
    return out + [x for x in PRE_EXTRA if x not in out]

PRE_RE = re.compile(r"(// PRE:start[^\n]*\n)const PRE=\[.*?\];\n(// PRE:end)", re.S)

def precache_source():
    return "const PRE=[" + ",".join("'%s'" % u for u in precache_list()) + "];\n"

def sync_precache(write=True):
    """regenerate the PRE list in sw.js; returns True when it was already up to date"""
    f = root / 'sw.js'
    t = f.read_text(encoding='utf-8')
    u = PRE_RE.sub(lambda m: m.group(1) + precache_source() + m.group(2), t)
    if u != t and write:
        f.write_text(u, encoding='utf-8')
        print('sw.js precache list regenerated')
    return u == t

def tracked():
    """files that are served with a long cache and therefore need a version bump when they change"""
    fs = [f for f in root.glob('*.js') if not f.name.startswith('lang (')]
    fs += [root / 'style.css', root / 'admin-bundle.css']
    fs += sorted((root / 'i18n').glob('*.json'))
    fs += sorted((root / 'i18n' / 'admin').glob('*.json'))
    return sorted(f for f in fs if f.exists())

def digest():
    out = {}
    for f in tracked():
        # the ?v= number itself is ignored, so a bump does not look like an edit
        t = VER.sub('?v=N', f.read_text(encoding='utf-8'))
        t = re.sub(r'zest-v\d+', 'zest-vN', t)
        out[str(f.relative_to(root))] = hashlib.sha256(t.encode('utf-8')).hexdigest()[:16]
    return out

def sitemap_dates():
    sm = root / 'sitemap.xml'
    if not sm.exists():
        return
    def one(m):
        page = m.group(1).rsplit('/', 1)[-1] or 'index.html'
        if page == '':
            page = 'index.html'
        try:
            d = subprocess.run(['git', 'log', '-1', '--format=%cs', '--', page], cwd=root, capture_output=True, text=True, timeout=10).stdout.strip()
        except Exception:
            d = ''
        return m.group(0) if not d else re.sub(r'<lastmod>[^<]*</lastmod>', '<lastmod>%s</lastmod>' % d, m.group(0))
    t = sm.read_text(encoding='utf-8')
    u = re.sub(r'<url><loc>([^<]*)</loc>.*?</url>', one, t)
    if u != t:
        sm.write_text(u, encoding='utf-8')
        print('sitemap dates refreshed from git history')

VERSION_JS = root / 'zestest' / 'version.js'
VERSION_RE = re.compile(r'export const VERSION = (\d+);')

def write_version(new):
    """zestest/version.js feeds GET /version, so the Worker can tell which build it is"""
    import datetime
    VERSION_JS.write_text("// Written by tools/build.py --bump (same number as the ?v= of the site). GET /version returns it, so you can see which build is live.\nexport const VERSION = %d;\nexport const BUILT = '%s'; // date of the build, shown by the /version chat command\n" % (new, datetime.date.today().isoformat()), encoding='utf-8')

STAMP_RE = re.compile(r'<time id="updated" datetime="[^"]*">[^<]*</time>')

def install_hash():
    """fingerprint of install.html without the ?v= numbers and without the 'Last updated' date itself"""
    t = (root / 'install.html').read_text(encoding='utf-8')
    return hashlib.sha256(STAMP_RE.sub('<time/>', VER.sub('?v=N', t)).encode('utf-8')).hexdigest()[:16]

def stamp_install():
    """'Last updated' on the install page = the day install.html last changed (found by comparing fingerprints at --bump time)"""
    f = root / 'install.html'
    if not f.exists() or not STAMP_RE.search(f.read_text(encoding='utf-8')):
        return None
    prev = {}
    if MANIFEST.exists():
        prev = json.loads(MANIFEST.read_text(encoding='utf-8')).get('install', {})
    h = install_hash()
    date = prev.get('date') if prev.get('hash') == h and prev.get('date') else datetime.date.today().isoformat()
    d = datetime.date.fromisoformat(date)
    tag = '<time id="updated" datetime="%s">%s %d, %d</time>' % (date, d.strftime('%B'), d.day, d.year)
    t = f.read_text(encoding='utf-8')
    u = STAMP_RE.sub(lambda m: tag, t)
    if u != t:
        f.write_text(u, encoding='utf-8')
    return {'hash': h, 'date': date}

def bump(new):
    n = 0
    write_version(new)
    sync_precache()
    for f in sorted(list(root.glob('*.html')) + list(root.glob('*.js'))):
        if f.name.startswith('lang ('):
            continue
        t = f.read_text(encoding='utf-8')
        u = VER.sub('?v=%d' % new, t)
        if f.name == 'sw.js':
            u = re.sub(r"zest-v\d+", 'zest-v%d' % new, u)
        if u != t:
            f.write_text(u, encoding='utf-8')
            n += 1
    stamp = stamp_install()
    data = {'version': new, 'files': digest()}
    if stamp:
        data['install'] = stamp
    MANIFEST.write_text(json.dumps(data, indent=1, sort_keys=True) + '\n', encoding='utf-8')
    print('version -> %d (%d files updated), hashes saved' % (new, n))
    sitemap_dates()

def check():
    bad = []
    versions = {}
    for f in sorted(list(root.glob('*.html')) + list(root.glob('*.js'))):
        if f.name.startswith('lang ('):
            continue
        for v in set(VER.findall(f.read_text(encoding='utf-8'))):
            versions.setdefault(v, []).append(f.name)
    if len(versions) > 1:
        bad.append('different ?v= numbers in use: ' + ', '.join('%s (%s)' % (k, ','.join(v[:3])) for k, v in versions.items()))
    cache = re.search(r'zest-v(\d+)', (root / 'sw.js').read_text(encoding='utf-8'))
    if cache and ('?v=' + cache.group(1)) not in versions:
        bad.append('sw.js cache name zest-v%s does not match the ?v= number' % cache.group(1))
    vm = VERSION_RE.search(VERSION_JS.read_text(encoding='utf-8')) if VERSION_JS.exists() else None
    if not vm or (versions and '?v=' + vm.group(1) not in versions):
        bad.append('zestest/version.js does not match the ?v= number (run: python3 tools/build.py --bump)')
    if not sync_precache(write=False):
        bad.append('sw.js precache list is out of date (run: python3 tools/build.py --bump)')
    if not MANIFEST.exists():
        bad.append('.build-hashes.json missing: run  python3 tools/build.py --bump')
    else:
        old = json.loads(MANIFEST.read_text(encoding='utf-8')).get('files', {})
        new = digest()
        for k in sorted(set(old) | set(new)):
            if old.get(k) != new.get(k):
                bad.append('%s changed (or is new/removed) without a version bump' % k)
    if MANIFEST.exists() and (root / 'install.html').exists():
        st = json.loads(MANIFEST.read_text(encoding='utf-8')).get('install')
        if st and st.get('hash') != install_hash():
            bad.append('install.html changed: run the bump so its "Last updated" date is refreshed')
    if bad:
        print('BUILD CHECK FAILED')
        for b in bad:
            print(' -', b)
        print('fix: python3 tools/build.py --bump')
        sys.exit(1)
    print('build check ok (version %s)' % ','.join(versions) )

if __name__ == '__main__':
    a = sys.argv[1:]
    if '--check' in a:
        check()
    else:
        minify_css()
        if '--bump' in a:
            bump(current() + 1)
        elif '--set' in a:
            bump(int(a[a.index('--set') + 1]))
