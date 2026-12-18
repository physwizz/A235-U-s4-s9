# ADR-0001: Preserve root-level static web paths

- Status: Accepted
- Date: 2026-12-04

## Context

The static site is deployed directly from the repository root. HTML links, immutable asset URLs, `_headers`, the generated service-worker precache list, and the build hash/version tooling assume these paths.

## Decision

Keep the public web files at the repository root for now. Organize source ownership through documentation and checks rather than a physical move. A future move requires a deterministic build/export layer that preserves all externally visible URLs and passes offline, cache, and smoke tests.

## Consequences

This is less aesthetically modular than an `apps/web/src` tree, but avoids a risky no-build-system migration and preserves production behavior. The architecture check treats these paths as a deliberate constraint.
