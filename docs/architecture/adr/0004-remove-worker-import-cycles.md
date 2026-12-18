# ADR-0004: Remove Worker import cycles with leaf helper modules

- Status: Accepted
- Date: 2026-12-04

## Context

The Worker bot had two strongly connected dependency groups: a core/releases pair and a larger bot feature group centered on group dispatch, statistics, and moderation. These cycles made module initialization and ownership harder to reason about.

## Decision

Extract side-effect-light shared helpers into leaf modules:

- `bot/group-shared.js` owns group parsing, language/welcome helpers, and common presentation helpers. `bot/group.js` remains the command composition root; feature modules no longer import it.
- `bot/core-shared.js` owns shared site configuration and editor-to-Telegram formatting helpers.
- `bot/stats-shared.js` owns statistics primitives, configuration cache, date helpers, and shared counters. Feature modules use lazy imports for the few operations that intentionally cross back into statistics orchestration.
- `bot/moderation-shared.js` owns shared moderation policy and target parsing helpers. Warning persistence and moderation command orchestration remain in their respective modules.

The architecture fitness check now uses an empty cycle baseline and fails if any Worker import cycle is introduced.

## Consequences

The Worker dependency graph is acyclic without splitting the deployment into microservices. Shared leaf modules have narrower responsibilities, while dispatch/orchestration modules depend on feature modules rather than being depended upon by them. Dynamic imports are limited to async runtime call boundaries where feature orchestration invokes statistics flushing.
