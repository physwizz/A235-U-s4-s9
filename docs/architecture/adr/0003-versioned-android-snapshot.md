# ADR-0003: Treat Android web assets as a versioned snapshot

- Status: Accepted
- Date: 2026-12-04

## Context

The Android WebView bundle is not byte-identical to the current website. It has platform-specific script loading and logout behavior, and its app/service-worker versioning is independent from the website release.

## Decision

Keep `android/app/src/main/assets/public` as an explicitly versioned snapshot. Record file hashes in `android/ASSET_SNAPSHOT.json`. Intentional changes require review and an explicit `npm run architecture:snapshot`; no automatic overwrite from the website root is allowed.

## Consequences

The Android app can lag the website intentionally. Drift becomes visible and reviewable rather than silently overwriting Android-specific behavior. A future shared-source pipeline must first encode platform differences as build-time variants.
