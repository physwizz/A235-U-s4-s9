# Project Zest v245 — Testing & Release Readiness

## Implemented

- Production deployment is no longer triggered by pushes to `main`. The GitHub Actions CI workflow exposes a manual `deploy_production` boolean, defaulting to false, and the production job runs only when explicitly enabled. Configure the GitHub `production` Environment with a required reviewer.
- Added a manual Staging smoke workflow. It reads only the dedicated `STAGING_SITE_URL` and `STAGING_API_URL` repository variables and performs GET-only checks through the existing smoke suite.
- Added a fail-closed staging wrapper that requires HTTPS, rejects embedded credentials/query/fragment, rejects missing variables, rejects production origins from `config.js`, and requires distinct site/API origins.
- Added regression tests for the manual deployment gate, staging workflow wiring, and refusal of missing/production URLs.

## Local verification

- `node --test --test-force-exit --test-concurrency=1`: **369 passed, 0 failed**.
- `python3 tools/check.py`: build/version, syntax, local links, headers, secret-file, and translation checks.
- `python3 tools/check-architecture.py`: Worker dependency graph and Android asset snapshot consistency.
- `npm run lint:strict`: **not run successfully in this offline working environment** because `node_modules` is absent and `eslint` is not installed. CI installs declared development dependencies before running it.
- Android Gradle build/device test: **not available in this archive** because the root Gradle settings and Gradle wrapper are absent.

## Remaining external evidence before a final 10/10

1. Configure a genuinely isolated Cloudflare Staging Worker, KV namespace, R2 bucket (if used), secrets, and Durable Object migration plan. The existing production Wrangler configuration contains production resource identifiers and a class-transfer migration; it must not be reused as Staging.
2. Set `STAGING_SITE_URL` and `STAGING_API_URL` as GitHub Actions repository variables and run the manual **Staging smoke test** workflow.
3. The archive has no Android Gradle wrapper/root settings files; supply the complete Android build project and run a Gradle build plus real-device/WebView smoke tests.
4. Enable required reviewers on the GitHub `production` Environment and perform any production release manually after Staging sign-off.

## Safety

- No deployment or remote migration was performed.
- No production secrets or resource IDs were changed.
- Protected original v225 archive and `admin.css` remain untouched.
