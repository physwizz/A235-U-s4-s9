# Worker Circular Dependency Removal Report

Date: 2026-12-04
Base: Project Zest Architecture Upgrade archive

## Result

- Removed both previously recorded Worker strongly connected dependency groups.
- Current Worker graph: 58 JavaScript modules, **0 circular dependency groups**.
- `docs/architecture/known-worker-cycles.json` now records an empty accepted baseline.
- Architecture fitness checks fail if a new cycle is introduced.

## Refactoring

- Extracted group utilities and welcome helpers into `zestest/parts/bot/group-shared.js`; `group.js` is now the command composition root.
- Extracted shared site config and Telegram HTML formatting into `core-shared.js`.
- Extracted low-level statistics/configuration primitives into `stats-shared.js`.
- Extracted moderation policy and target parsing helpers into `moderation-shared.js`.
- Updated dependent modules to import from leaf helper modules and used lazy imports only for asynchronous statistics flush boundaries.
- Updated architecture overview and added ADR-0004.

## Verification

- `python3 tools/check.py`: passed.
- `python3 tools/check-architecture.py`: passed; 58 Worker modules, 0 circular groups, 125 Android snapshot files verified.
- `node --check` for all Worker JavaScript files: passed.
- `node --test tests/architecture.test.mjs`: passed.
- Full `node --test`: 283 tests reached; the process did not exit before the execution timeout. Earlier run exposed missing imports during refactoring; those were corrected before the final run. A clean process exit remains unverified.
- No deployment was attempted.

## Compatibility

No public API paths or payload schemas were intentionally changed. Existing command handlers retain their exported behavior. Android assets were not modified.
