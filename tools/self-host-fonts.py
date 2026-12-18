#!/usr/bin/env python3
"""Move the Google Fonts (about.html, install.html) onto your own domain.

  python3 tools/self-host-fonts.py            download the fonts + switch the pages + tighten the CSP
  python3 tools/self-host-fonts.py --apply    only switch the pages + CSP (fonts/ already exists)

Needs internet (run it on your computer, not in a sandbox). Why: visitors' IPs stop going to Google,
two third-party hosts leave the CSP, and the first paint no longer waits for another origin.
Afterwards run:  python3 tools/build.py --bump   and  python3 tools/check.py
"""
import re, sys, pathlib, urllib.request

root = pathlib.Path(__file__).resolve().parent.parent
FAMILIES = [  # same weights the pages already ask for
    'Plus+Jakarta+Sans:wght@400;500;600;700;800',
    'Space+Grotesk:wght@600;700',
]
UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36'  # => woff2 files

def get(url):
    req = urllib.request.Request(url, headers={'User-Agent': UA})
    return urllib.request.urlopen(req, timeout=30).read()

def download():
    out = root / 'fonts'
    out.mkdir(exist_ok=True)
    css = get('https://fonts.googleapis.com/css2?' + '&'.join('family=' + f for f in FAMILIES) + '&display=swap').decode('utf-8')
    def grab(m):
        url = m.group(1)
        name = re.sub(r'[^A-Za-z0-9._-]', '_', url.split('/')[-1])
        if not name.endswith('.woff2'):
            name += '.woff2'
        (out / name).write_bytes(get(url))
        return 'url(%s)' % name
    css = re.sub(r'url\((https://fonts\.gstatic\.com/[^)]+)\)', grab, css)
    (out / 'fonts.css').write_text(css, encoding='utf-8')
    print('saved %d font files + fonts/fonts.css' % len(list(out.glob('*.woff2'))))

def apply():
    for page in ('about.html', 'install.html'):
        f = root / page
        t = f.read_text(encoding='utf-8')
        t = re.sub(r'<link rel="preconnect" href="https://fonts\.(?:googleapis|gstatic)\.com"[^>]*>\s*', '', t)
        t = re.sub(r'<link (?:rel="stylesheet" )?href="https://fonts\.googleapis\.com/css2[^"]*"(?: rel="stylesheet")?>',
                   '<link rel="stylesheet" href="fonts/fonts.css">', t)
        f.write_text(t, encoding='utf-8')
    h = root / '_headers'
    t = h.read_text(encoding='utf-8')
    t = t.replace(" https://fonts.googleapis.com;", ";").replace("font-src https://fonts.gstatic.com;", "font-src 'self';")
    h.write_text(t, encoding='utf-8')
    print('pages and _headers switched to the local fonts')

if __name__ == '__main__':
    if '--apply' not in sys.argv:
        download()
    if not (root / 'fonts' / 'fonts.css').exists():
        sys.exit('fonts/fonts.css missing: run without --apply first')
    apply()
