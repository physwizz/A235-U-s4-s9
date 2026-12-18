#!/usr/bin/env python3
"""Read-only smoke test for an explicitly configured, isolated staging environment.

Configure repository variables STAGING_SITE_URL and STAGING_API_URL, then run the
manual GitHub Actions workflow. This script never deploys or mutates remote data.
"""
import os
import re
import subprocess
import sys
from urllib.parse import urlsplit
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def origin(value: str) -> str:
    parsed = urlsplit(value)
    if parsed.scheme != 'https' or not parsed.hostname or parsed.username or parsed.password:
        raise ValueError('URLs must be valid HTTPS origins without embedded credentials')
    if parsed.query or parsed.fragment:
        raise ValueError('URLs must not include query strings or fragments')
    return f'{parsed.scheme}://{parsed.netloc}'.lower()


def configured_origin(key: str) -> str | None:
    config = (ROOT / 'config.js').read_text(encoding='utf-8')
    match = re.search(r"\b%s:\s*'([^']*)'" % re.escape(key), config)
    if not match:
        return None
    try:
        return origin(match.group(1))
    except ValueError:
        return None


def main() -> int:
    site = os.environ.get('STAGING_SITE_URL', '').strip().rstrip('/')
    api = os.environ.get('STAGING_API_URL', '').strip().rstrip('/')
    if not site or not api:
        print('STAGING_SMOKE_BLOCKED: set STAGING_SITE_URL and STAGING_API_URL repository variables first')
        return 2
    try:
        site_origin, api_origin = origin(site), origin(api)
    except ValueError as exc:
        print(f'STAGING_SMOKE_BLOCKED: {exc}')
        return 2

    production = {x for x in (configured_origin('SITE'), configured_origin('API')) if x}
    if site_origin in production or api_origin in production:
        print('STAGING_SMOKE_BLOCKED: a staging URL points to a production origin from config.js')
        return 2
    if site_origin == api_origin:
        print('STAGING_SMOKE_BLOCKED: staging site and API must use distinct origins')
        return 2

    print('STAGING_SMOKE: running GET-only checks against the configured staging origins')
    result = subprocess.run([sys.executable, str(ROOT / 'tools' / 'smoke.py'), site, api], cwd=ROOT)
    return result.returncode


if __name__ == '__main__':
    raise SystemExit(main())
