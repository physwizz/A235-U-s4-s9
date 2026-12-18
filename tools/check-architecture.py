#!/usr/bin/env python3
"""Architecture fitness checks for Project Zest.

The site deliberately remains a root-level static asset app because Workers Assets,
its service-worker precache list, and immutable cache URLs depend on those paths.
Android is a separately versioned, intentional asset snapshot (not a live mirror).
"""
from __future__ import annotations
import argparse, hashlib, json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ANDROID_ASSETS = ROOT / 'android/app/src/main/assets/public'
SNAPSHOT = ROOT / 'android/ASSET_SNAPSHOT.json'
CYCLE_BASELINE = ROOT / 'docs/architecture/known-worker-cycles.json'
IMPORT_RE = re.compile(r'''(?:\bfrom\s*|\bimport\s*)['\"](\.[^'\"]+)['\"]''')


def sha(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def worker_graph():
    graph = {}
    for path in sorted((ROOT / 'zestest').rglob('*.js')):
        rel = path.relative_to(ROOT).as_posix()
        graph[rel] = []
        for spec in IMPORT_RE.findall(path.read_text(encoding='utf-8')):
            target = (path.parent / spec).resolve()
            if not target.suffix:
                target = target.with_suffix('.js')
            if not target.exists():
                raise ValueError(f'{rel}: unresolved relative import {spec}')
            target_rel = target.relative_to(ROOT).as_posix()
            if not target_rel.startswith('zestest/'):
                raise ValueError(f'{rel}: Worker imports outside zestest/: {spec}')
            graph[rel].append(target_rel)
    return graph


def strongly_connected(graph):
    index = 0
    indices, low, stack, on_stack, components = {}, {}, [], set(), []
    def visit(node):
        nonlocal index
        indices[node] = low[node] = index
        index += 1
        stack.append(node); on_stack.add(node)
        for nxt in graph[node]:
            if nxt not in indices:
                visit(nxt); low[node] = min(low[node], low[nxt])
            elif nxt in on_stack:
                low[node] = min(low[node], indices[nxt])
        if low[node] == indices[node]:
            component = []
            while True:
                item = stack.pop(); on_stack.remove(item); component.append(item)
                if item == node: break
            if len(component) > 1 or node in graph[node]:
                components.append(sorted(component))
    for node in graph:
        if node not in indices: visit(node)
    return sorted(components)


def snapshot_data():
    if not ANDROID_ASSETS.is_dir():
        raise ValueError('Android bundled assets directory is missing')
    files = {p.relative_to(ANDROID_ASSETS).as_posix(): sha(p)
             for p in sorted(ANDROID_ASSETS.rglob('*')) if p.is_file()}
    app_gradle = (ROOT / 'android/app/build.gradle.kts').read_text(encoding='utf-8')
    version_name = re.search(r'versionName\s*=\s*"([^"]+)"', app_gradle)
    sw = (ANDROID_ASSETS / 'sw.js').read_text(encoding='utf-8')
    cache = re.search(r"zest-v(\d+)", sw)
    return {
        'schemaVersion': 1,
        'policy': 'versioned-snapshot; do-not-auto-sync-from-web-root',
        'androidVersionName': version_name.group(1) if version_name else None,
        'serviceWorkerCacheVersion': int(cache.group(1)) if cache else None,
        'fileCount': len(files),
        'files': files,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--refresh-android-snapshot', action='store_true',
                        help='approve current Android asset contents as the new snapshot')
    parser.add_argument('--accept-worker-cycle-baseline', action='store_true',
                        help='explicitly accept the current Worker dependency-cycle baseline')
    args = parser.parse_args()
    errors = []
    try:
        graph = worker_graph()
        cycles = strongly_connected(graph)
        if args.accept_worker_cycle_baseline:
            CYCLE_BASELINE.write_text(json.dumps({'schemaVersion': 1, 'knownStronglyConnectedComponents': cycles}, indent=2) + '\n', encoding='utf-8')
            print(f'accepted Worker dependency-cycle baseline: {len(cycles)} groups')
            return 0
        if args.refresh_android_snapshot:
            SNAPSHOT.write_text(json.dumps(snapshot_data(), indent=2) + '\n', encoding='utf-8')
            print('Android asset snapshot recorded; Worker cycle baseline was not changed')
            return 0
        baseline = json.loads(CYCLE_BASELINE.read_text(encoding='utf-8'))['knownStronglyConnectedComponents']
        baseline_set = {tuple(x) for x in baseline}
        current_set = {tuple(x) for x in cycles}
        new_cycles = sorted(current_set - baseline_set)
        if new_cycles:
            errors.append('new Worker circular dependency group(s): ' + '; '.join(', '.join(x) for x in new_cycles))
        removed = sorted(baseline_set - current_set)
        if removed:
            print(f'architecture: {len(removed)} previously recorded Worker cycle group(s) removed')
        snapshot = json.loads(SNAPSHOT.read_text(encoding='utf-8'))
        actual = snapshot_data()
        if actual['files'] != snapshot.get('files', {}):
            changed = sorted(set(actual['files']) ^ set(snapshot.get('files', {})) |
                             {k for k in set(actual['files']) & set(snapshot.get('files', {})) if actual['files'][k] != snapshot['files'][k]})
            errors.append('Android asset snapshot drift: ' + ', '.join(changed[:12]) + (' ...' if len(changed) > 12 else '') + '; approve intentionally with --refresh-android-snapshot')
        if actual['androidVersionName'] != snapshot.get('androidVersionName'):
            errors.append('Android versionName changed without refreshing its asset snapshot')
        if actual['serviceWorkerCacheVersion'] != snapshot.get('serviceWorkerCacheVersion'):
            errors.append('Android service-worker cache version changed without refreshing its asset snapshot')
        if snapshot.get('policy') != 'versioned-snapshot; do-not-auto-sync-from-web-root':
            errors.append('Android snapshot policy marker is missing or invalid')
        print(f'architecture: {len(graph)} Worker modules, {len(cycles)} known circular groups, {actual["fileCount"]} Android snapshot files')
    except (OSError, ValueError, KeyError, json.JSONDecodeError) as exc:
        errors.append(str(exc))
    if errors:
        print('ARCHITECTURE CHECK FAILED')
        for error in errors: print(' - ' + error)
        return 1
    print('architecture checks passed (no new cycles; Android snapshot matches its manifest)')
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
