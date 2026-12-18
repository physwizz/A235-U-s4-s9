# Architecture Upgrade — Implementation Report

Date: 2026-12-04
Base: Project Zest v224 benchmark archive

## Implemented

- Added `docs/architecture/overview.md` describing the actual web, Worker, Android, test, and tooling boundaries.
- Added ADR-0001 (preserve root-level static web paths), ADR-0002 (modular-monolith Worker), and ADR-0003 (versioned Android asset snapshot).
- Added `tools/check-architecture.py` and `npm run architecture:check`.
- Added a checked Android snapshot manifest at `android/ASSET_SNAPSHOT.json` for all 125 bundled files.
- Added `npm run architecture:snapshot` for an explicit, reviewable snapshot refresh.
- Added a fitness test at `tests/architecture.test.mjs`.
- Integrated the architecture check into `npm run verify` and GitHub Actions CI.
- Updated README architecture instructions.

## Verification results

- `python3 tools/check.py`: passed.
- `python3 tools/check-architecture.py`: passed; 54 Worker JavaScript modules inspected, 2 existing circular-dependency groups recorded, 125 Android snapshot files verified.
- `node --test tests/architecture.test.mjs`: passed.
- Full `node --test`: 283 test cases reported as passing in the output, but the Node test process did not exit after the final reported test before the execution timeout. Treat the full-suite run as inconclusive until the lingering process handle is identified.
- ESLint was not run because dependencies are not installed in this environment.
- `npm install --package-lock-only`: registry request timed out; offline retry confirmed the package metadata is not cached. No fabricated lockfile was added.
- No deployment was attempted.

## Remaining work before claiming 10/10

1. Remove the two existing circular dependency groups in `zestest/parts/bot/` by extracting stable shared contracts/helpers and injecting dependencies at composition boundaries.
2. Introduce explicit API request/response contracts and contract tests without changing existing public payloads.
3. Decide whether web source files should remain root-level or move behind a deterministic build/export pipeline. Do not move them until URL, cache, service-worker, and Android compatibility tests exist.
4. Install dependencies in a network-enabled environment, generate and commit the npm lockfile, and switch CI to `npm ci` only after the lockfile is verified.
5. Identify and close the open handle that prevents `node --test` from exiting after its last reported test; then run full `npm run verify` cleanly.
6. Run Android Gradle build and device/WebView smoke tests in an environment with Android SDK, JDK, and Gradle available.
7. Run staging deployment and smoke tests before production deployment.

## Important compatibility note

The Android assets are not a byte-for-byte mirror of the current website. The current bundle has platform-specific differences and an independently versioned app/service-worker snapshot. `android/ASSET_SNAPSHOT.json` makes this explicit and detects unreviewed drift; it does not auto-sync or overwrite the Android bundle.

## Assessment

This upgrade establishes enforceable architecture documentation, a CI fitness gate, and explicit Android snapshot governance. It is a safe architecture-hardening milestone, not a completed 10/10 architecture refactor. The remaining circular dependencies, contracts, lockfile, and full verification work must be completed before assigning a perfect score.


## Circular dependency removal follow-up

- Removed both previously recorded Worker dependency cycles; the Worker import graph now has 0 strongly connected circular groups across 58 JavaScript modules.
- Added `group-shared.js`, `core-shared.js`, `stats-shared.js`, and `moderation-shared.js` to isolate shared leaf responsibilities.
- `group.js` is now a composition root; feature modules import shared group helpers rather than the dispatcher.
- Updated `known-worker-cycles.json` to an empty baseline and made the architecture test enforce the cycle-free state.
- Verification: `tools/check.py`, architecture check, all Worker `node --check` syntax checks, architecture test, and Worker test file (6/6) passed. The full `node --test` run reached all 283 reported tests but did not exit before the execution timeout; clean process exit remains unverified.
- See `ARCHITECTURE_CYCLE_REMOVAL_REPORT.md` and ADR-0004 for details.
