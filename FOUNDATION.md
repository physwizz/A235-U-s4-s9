# Project Zest Foundation — v218

## Purpose

Foundation is the engineering hardening phase for Project Zest. It prioritizes
reliability, repeatable releases, security boundaries, maintainability, and
clear operational limits over adding new end-user features.

## Current baseline inspected

- Source archive: `Project-Zest-v217-Zest-Studio-Platform.zip`.
- Existing regression suite before Foundation changes: **316 passed, 0 failed**.
- Existing `npm run check`: passed (build/version consistency, JavaScript syntax,
  local HTML references, cache headers, secret-like files, and translation limits).
- Existing CI workflow runs checks, dependency audits, strict ESLint, and tests.
- Security response headers and dedicated security regression tests are present.
- The project declares Node.js `>=22.12`; the inspected environment used Node.js 22.16.

## Foundation changes in v218

1. Added `npm run foundation` as a repeatable local validation command.
2. Added `tools/foundation.py` to check required project/CI/security files,
   runtime versions, build checks, and the automated regression suite.
3. The validation command reports unavailable tools and missing reproducibility
   assets as warnings; it never claims that a skipped check passed.
4. Added this document to record scope, verified baseline, limitations, and the
   production-release checklist.

## Known gaps — do not treat as completed

- `package-lock.json` is absent. CI currently falls back to `npm install`, so
  dependency resolution is not pinned for reproducible installs.
- ESLint is declared in `devDependencies`, but it was not installed in the
  inspected environment. Strict lint must be run after installing dependencies.
- Live smoke tests require deployed site/API endpoints and network access.
- No production deployment, Cloudflare configuration review, or live security
  penetration test is included in this local Foundation build.
- A passing local test suite does not establish that external AI, cloud sync,
  marketplace, or collaboration services are configured.

## Recommended release sequence

1. Install dependencies and commit a reviewed lockfile; use `npm ci` in CI.
2. Run `npm run verify` (build checks, strict ESLint, regression tests).
3. Review `SECURITY_AUDIT.md`, secrets, Cloudflare bindings, and production
   environment settings.
4. Deploy to staging, then run `python3 tools/smoke.py` against explicit URLs.
5. Obtain approval before production deployment; keep rollback artifacts.

## Commands

```bash
npm run foundation
npm run verify
python3 tools/smoke.py https://your-site.example https://your-api.example
```

`foundation` is a local validation convenience, not a deployment command.
