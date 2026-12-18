#!/usr/bin/env python3
"""Pre-deploy checks (run from the repo root; CI runs it on every push).

  python3 tools/check.py

1. version numbers / hashes are in sync (tools/build.py --check)
2. every .js (site + worker) passes `node --check`; JSON files parse
3. every local file an HTML page points to exists
4. _headers still detaches the inherited Cache-Control for sw.js and config.js
5. no secret-looking file is about to be shipped
6. the .github YAML files parse (when PyYAML is installed)
7. no language lacks more than I18N_MAX_MISSING percent of the translated texts (default: 65 in 2026-12, 2 points lower every month, floor 30)
"""
import os, re, sys, json, subprocess, pathlib, shutil

root = pathlib.Path(__file__).resolve().parent.parent
errors = []

r = subprocess.run([sys.executable, str(root / 'tools' / 'build.py'), '--check'], capture_output=True, text=True)
print(r.stdout.strip())
if r.returncode:
    errors.append('build.py --check failed')

r = subprocess.run([sys.executable, str(root / 'tools' / 'build-admin-css.py'), '--check'], capture_output=True, text=True)
print(r.stdout.strip())
if r.returncode:
    errors.append('admin-bundle.css out of date (run tools/build-admin-css.py)')

node = shutil.which('node')
if node:
    for f in sorted(list(root.glob('*.js')) + list((root / 'zestest').rglob('*.js'))):
        if f.name.startswith('lang ('):
            continue
        c = subprocess.run([node, '--check', str(f)], capture_output=True, text=True)
        if c.returncode:
            errors.append('syntax error in %s: %s' % (f.relative_to(root), c.stderr.strip().splitlines()[0] if c.stderr.strip() else ''))
else:
    print('node not found: skipping JS syntax check')

for f in list((root / 'i18n').glob('*.json')) + [root / 'manifest.webmanifest']:
    try:
        json.loads(f.read_text(encoding='utf-8'))
    except Exception as e:
        errors.append('bad JSON %s: %s' % (f.name, e))

# translations: Arabic is the full set; report (never fail) the keys the other languages still lack
_d = {f.stem: json.loads(f.read_text(encoding='utf-8')) for f in sorted((root / 'i18n').glob('*.json'))}
_all = set().union(*[set(v) for v in _d.values()]) if _d else set()
_missing = {c: sorted(_all - set(v)) for c, v in _d.items() if _all - set(v)}
if '--i18n' in sys.argv:
    for c, ks in _missing.items():
        print('\n== %s: %d missing' % (c, len(ks)))
        for k in ks:
            print('  ', k)
    sys.exit(0)
# a language that lacks more than I18N_MAX_MISSING percent of the texts fails the check (default 65; set 100 to turn it off, lower it as translations grow)
# With no I18N_MAX_MISSING set, the limit follows a schedule: 65% in 2026-12, 2 points lower every month, never under 30%.
# That is about 6 new translated texts per language per month; a language that falls behind fails the check (and the CI).
# ZEST_TODAY=YYYY-MM-DD pretends it is another day (used by tests/v134.test.mjs).
import datetime
I18N_START, I18N_STEP, I18N_FLOOR = 65.0, 2.0, 30.0
def i18n_limit(day):
    months = max(0, (day.year - 2026) * 12 + day.month - 12)
    return max(I18N_FLOOR, I18N_START - I18N_STEP * months)
_today = datetime.date.fromisoformat(os.environ.get('ZEST_TODAY') or datetime.date.today().isoformat())
_next = (_today.replace(day=1) + datetime.timedelta(days=32)).replace(day=1)
try:
    _max_missing = float(os.environ['I18N_MAX_MISSING']) if os.environ.get('I18N_MAX_MISSING') else i18n_limit(_today)
except ValueError:
    _max_missing = i18n_limit(_today)
print('i18n: limit this month %.0f%% missing (next month %.0f%%)' % (_max_missing, i18n_limit(_next)))
for c, ks in _missing.items():
    print('warning: i18n/%s.json lacks %d of %d texts (they show in English). List them: python3 tools/check.py --i18n' % (c, len(ks), len(_all)))
    _pct = 100.0 * len(ks) / len(_all)
    if _pct > _max_missing:
        errors.append('i18n/%s.json lacks %.0f%% of the texts (limit %.0f%%, env I18N_MAX_MISSING, or the monthly schedule in tools/check.py)' % (c, _pct, _max_missing))

ref = re.compile(r'(?:src|href)="([^":#?]+)(?:\?[^"]*)?"')
for h in sorted(root.glob('*.html')):
    for m in ref.finditer(h.read_text(encoding='utf-8')):
        p = m.group(1)
        if p.startswith(('/', 'http', 'mailto', 'data', 'tel', 'javascript')) or p in ('.', './'):
            continue
        if not (root / p).exists():
            errors.append('%s points to missing file %s' % (h.name, p))

hd = (root / '_headers').read_text(encoding='utf-8')
for path in ('/sw.js', '/config.js'):
    if not re.search(r'^%s\n\s+! Cache-Control\n\s+Cache-Control: no-cache' % re.escape(path), hd, re.M):
        errors.append('_headers: %s must detach the inherited Cache-Control ("! Cache-Control")' % path)

# security.txt carries an Expires date (RFC 9116); an expired file is treated as stale by scanners. Fail 30 days before, warn 90 days before.
import datetime
_st = root / '.well-known' / 'security.txt'
if _st.exists():
    _m = re.search(r'^Expires:\s*(\d{4}-\d{2}-\d{2})', _st.read_text(encoding='utf-8'), re.M)
    if not _m:
        errors.append('.well-known/security.txt has no Expires: line')
    else:
        _left = (datetime.date.fromisoformat(_m.group(1)) - datetime.date.today()).days
        if _left < 30:
            errors.append('.well-known/security.txt expires in %d days (%s): renew the Expires: line' % (_left, _m.group(1)))
        elif _left < 90:
            print('warning: .well-known/security.txt expires in %d days (%s)' % (_left, _m.group(1)))

# GitHub workflow / config YAML must parse (an unquoted ": " inside a step name breaks the whole file). Needs PyYAML; skipped when it is not installed.
try:
    import yaml as _yaml
except ImportError:
    _yaml = None
if _yaml:
    for _f in sorted(list((root / '.github').rglob('*.yml')) + list((root / '.github').rglob('*.yaml'))):
        try:
            _yaml.safe_load(_f.read_text(encoding='utf-8'))
        except Exception as e:
            errors.append('bad YAML %s: %s' % (_f.relative_to(root), str(e).splitlines()[0]))
else:
    print('note: PyYAML not installed, .github YAML files were not checked (pip install pyyaml)')

for pat in ('.dev.vars', '.env', '*.bak', '*.pem'):
    for f in root.rglob(pat):
        if 'node_modules' not in f.parts:
            errors.append('secret-looking file present: %s' % f.relative_to(root))

if errors:
    print('\nCHECKS FAILED')
    for e in errors:
        print(' -', e)
    sys.exit(1)
print('all checks passed')
