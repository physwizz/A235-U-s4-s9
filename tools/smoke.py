#!/usr/bin/env python3
"""Quick look at the LIVE site and Worker after a deploy (nothing is changed, only GET requests).

  python3 tools/smoke.py                      # addresses from config.js
  python3 tools/smoke.py https://site https://api/   # or give them
  python3 tools/smoke.py --device SM-A235F    # model used for /ota and /latest (default: DEVICE in config.js)

Exit code 0 = everything fine, 1 = something failed (each line says what).
"""
import json, re, sys, pathlib, urllib.request, urllib.error

root = pathlib.Path(__file__).resolve().parent.parent
cfg = (root / 'config.js').read_text(encoding='utf-8')
def conf(k, d=''):
    m = re.search(r"\b%s:\s*'([^']*)'" % k, cfg)
    return m.group(1) if m else d

args = sys.argv[1:]
device = conf('DEVICE', 'A235F')
if '--device' in args:
    i = args.index('--device'); device = args[i + 1]; del args[i:i + 2]
site = (args[0] if args else conf('SITE')).rstrip('/')
api = (args[1] if len(args) > 1 else conf('API')).rstrip('/')
device = re.sub(r'^SM-', '', device.upper())

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None
opener = urllib.request.build_opener(NoRedirect)

def get(url, follow=False):
    # follow: Cloudflare answers /page.html with a 307 to /page, a browser just follows it
    try:
        r = (urllib.request.urlopen if follow else opener.open)(urllib.request.Request(url, headers={'User-Agent': 'zest-smoke/1'}), timeout=20)
        return r.status, dict(r.headers), r.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read()
    except Exception as e:  # network down, DNS, TLS ...
        return 0, {}, str(e).encode()

failed = 0
def check(name, ok, why=''):
    global failed
    print(('✅ ' if ok else '❌ ') + name + ('' if ok else '  ->  ' + why))
    failed += 0 if ok else 1

def js(body):
    try:
        return json.loads(body)
    except Exception:
        return None

for page in ('index.html', 'download.html', 'install.html', 'changelog.html', 'supported.html'):
    s, h, b = get('%s/%s' % (site, page), follow=True)
    check('site /' + page, s == 200 and b'</html>' in b.lower(), 'status %s' % s)
s, h, b = get(site + '/index.html', follow=True)
check('security headers', all(k in {x.lower() for x in h} for k in ('x-content-type-options', 'content-security-policy', 'strict-transport-security')) if s == 200 else False, 'missing X-Content-Type-Options / CSP / HSTS')
s, h, b = get(site + '/this-page-does-not-exist-zest')
check('site 404 page', s == 404 and b'Changelog' in b, 'status %s, or the 404 page has no useful links' % s)

s, h, b = get(api + '/roms'); roms = js(b)
check('api /roms is a list', s == 200 and isinstance(roms, list), 'status %s' % s)
if isinstance(roms, list) and roms:
    r = roms[0]
    check('latest build has a name, an https url and a date', bool(r.get('name')) and str(r.get('url', '')).startswith('https://') and bool(r.get('date')), json.dumps(r)[:120])
    check('latest build has a SHA256', bool(re.fullmatch(r'[0-9a-fA-F]{64}', r.get('sha256') or '')), 'no 64-char sha256 (the changelog page cannot show it)')
    dl = r.get('url', '')
    if dl.startswith(api) or '/dl/' in dl:
        s2, h2, _ = get(dl)
        check('download link redirects', s2 in (301, 302, 303, 307, 308) and bool(h2.get('Location') or h2.get('location')), 'status %s' % s2)
s, h, b = get(api + '/latest'); j = js(b)
check('api /latest', s == 200 and isinstance(j, dict), 'status %s' % s)
s, h, b = get('%s/latest?device=%s' % (api, device)); j = js(b)
check('api /latest?device=' + device, s == 200 and isinstance(j, dict), 'status %s' % s)
s, h, b = get('%s/ota/%s' % (api, device)); j = js(b)
ok = s == 200 and isinstance(j, dict) and isinstance(j.get('response'), list)
check('api /ota/' + device + ' is a list', ok, 'status %s' % s)
if ok and j['response']:
    e = j['response'][0]
    need = ('datetime', 'filename', 'id', 'romtype', 'size', 'url', 'version')
    check('/ota entry has ' + ', '.join(need), all(k in e for k in need), 'missing: ' + ', '.join(k for k in need if k not in e))
elif ok:
    print('ℹ️  /ota/%s is empty: write the model (for example SM-%s) in the release name or description' % (device, device))
s, h, b = get(api + '/ota/V130')
check('api /ota/V130 is refused (a version is not a phone)', s == 400, 'status %s' % s)

print('\n%s' % ('all good' if not failed else '%d check(s) failed' % failed))
sys.exit(1 if failed else 0)
