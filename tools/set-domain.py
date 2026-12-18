#!/usr/bin/env python3
"""Change the website domain everywhere (run from the repo root).

  python3 tools/set-domain.py --site https://example.com [--api https://api.example.com]

--site  the website address (config.js, pages, sitemap, robots, _headers CSP, security.txt, Worker CORS/chat lists)
--api   the Worker address, if it changes too (config.js API/WS, CSP connect-src, RSS link in the pages)
Afterwards: set SITE_URL on the Worker (Cloudflare variable: it is also honoured for CORS and the chat socket
without any code change), run  python3 tools/build.py --bump , then redeploy the site and zestest.
"""
import re, sys, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
if '--help' in sys.argv or '--site' not in sys.argv:
    print(__doc__); sys.exit(0)
new = sys.argv[sys.argv.index('--site') + 1].rstrip('/')
if not re.match(r'^https?://[^/\s]+$', new):
    sys.exit('--site must look like https://example.com (no path)')
def arg(name):
    return sys.argv[sys.argv.index(name) + 1].rstrip('/') if name in sys.argv else None

api_new = arg('--api')
if api_new and not re.match(r'^https?://[^/\s]+$', api_new):
    sys.exit('--api must look like https://api.example.com (no path)')
cfg = (root / 'config.js').read_text(encoding='utf-8')
m = re.search(r"SITE:\s*'([^']+)'", cfg)
if not m:
    sys.exit("can't find SITE in config.js")
old = m.group(1).rstrip('/')
ma = re.search(r"API:\s*'([^']+)'", cfg)
api_old = ma.group(1).rstrip('/') if ma else None
if old == new and not (api_new and api_new != api_old):
    sys.exit('already ' + new)
pairs = []
if old != new:
    pairs.append((old, new))
if api_new and api_old and api_new != api_old:
    pairs.append((api_old, api_new))
    # websocket address follows the API host
    pairs.append((re.sub(r'^https?', 'wss' if api_new.startswith('https') else 'ws', api_old), re.sub(r'^https?', 'wss' if api_new.startswith('https') else 'ws', api_new)))
skip = {'node_modules', '.git', 'tools', 'tests'}
exts = {'.html', '.js', '.xml', '.txt', '.json', '.jsonc', '.webmanifest', '.md'}
n = 0
for f in root.rglob('*'):
    if not f.is_file() or skip & set(f.relative_to(root).parts):
        continue
    if f.suffix not in exts and f.name != '_headers':
        continue
    t = f.read_text(encoding='utf-8', errors='ignore')
    u = t
    for o, nw in pairs:
        u = u.replace(o, nw)
    if u != t:
        f.write_text(u, encoding='utf-8'); n += 1
for o, nw in pairs:
    print('%s -> %s' % (o, nw))
print('%d files changed. Next: python3 tools/build.py --bump' % n)
