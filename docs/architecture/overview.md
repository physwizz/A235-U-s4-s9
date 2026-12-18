# Project Zest — Architecture Overview

## System shape

Project Zest is a deliberately small multi-runtime system, not a framework monorepo:

- **Web:** static HTML/CSS/JavaScript served by Cloudflare Workers Assets. Root-level public paths are a deployment contract: HTML references, immutable `?v=` URLs, `sw.js` precache entries, and `_headers` all rely on them. Do not move these files into `apps/web` unless a build/export layer preserves every deployed URL and the service-worker lifecycle.
- **API:** one Cloudflare Worker in `zestest/`. `index.js` is the deployment entry point and composes request handling, auth, caching, monitoring, backups, chat, and the chained `core → extras → bot` layers. `parts/` and `parts/bot/` are internal modules, not separately deployed services.
- **Android:** a native WebView shell with a bundled `android/app/src/main/assets/public` web snapshot. This snapshot is intentionally independently versioned and may contain platform-specific differences. It is not safe to overwrite it from the current web root automatically.
- **Tests and tooling:** `tests/` validates behavior; `tools/` owns build/versioning, deployment checks, release and recovery tasks.

## Dependency rules

1. Browser code must not import Cloudflare Worker modules.
2. Worker modules may import only other modules under `zestest/`; tests and tooling are not runtime dependencies.
3. Runtime bindings (KV, Durable Objects, AI, R2, rate limits) enter through the Worker environment and are passed to handlers; business modules should not reach into browser globals.
4. `zestest/index.js` is the only Worker deployment entry point. `zestest/wrangler.jsonc` is the API deployment configuration; root `wrangler.jsonc` is the static-site deployment configuration.
5. Public API payloads and paths are compatibility contracts. Change them only with corresponding client and contract tests.
6. Keep the web build hash/version and service-worker precache synchronized with `python3 tools/build.py --bump`.
7. Android bundled assets are an approved snapshot. After an intentional Android asset change, run `npm run architecture:snapshot` and review the manifest diff. Never refresh the snapshot merely to silence a failing check.

## Fitness checks

`npm run architecture:check` verifies Worker relative imports resolve and remain inside `zestest/`, rejects any circular dependency group (the accepted baseline is now empty), and verifies that the Android bundle matches its reviewed SHA-256 snapshot. The bot command dispatcher depends on shared group helpers rather than being imported by feature modules; statistics and moderation primitives are isolated from feature orchestration.

`npm run verify` runs build/link checks, architecture checks, strict lint, and the Node test suite. Deployments remain separate from verification.

## Current constraints and migration order

- Keep public web files at their current paths until a deterministic build/export step exists and URL parity is tested.
- Keep the Worker dependency graph acyclic. Shared helpers and policies belong in leaf modules; command dispatch and feature orchestration sit above them. Do not split into microservices just to remove imports.
- Treat Android asset updates as an explicit release operation. The current Android shell has its own app version and platform behavior.
- Generate and commit `package-lock.json` in a network-enabled development/CI environment before making `npm ci` mandatory. A lockfile must be npm-generated with real resolved versions and integrity hashes, never fabricated.
