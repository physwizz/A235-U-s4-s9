# ADR-0002: Keep the API as a modular monolith

- Status: Accepted
- Date: 2026-12-04

## Context

The API uses Cloudflare Worker bindings, one Durable Object deployment, and a chain of internal handlers. Splitting these handlers into separately deployed services would add operational and data-boundary complexity.

## Decision

Keep one Worker deployment with explicit internal modules and environment-injected bindings. Preserve `index.js` as composition root; keep `core`, `extras`, `bot`, and `chat` as internal domains. Reduce import cycles within the existing deployment rather than creating microservices.

## Consequences

Deployments and runtime configuration stay simple. Internal module boundaries need automated fitness checks and incremental cycle removal.
