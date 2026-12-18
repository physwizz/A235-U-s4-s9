# Project Zest v241 — Performance & Reliability Hardening

## Scope
- Improved browser-side Web Vitals collection: CLS uses the maximum session window (1-second gap / 5-second window), and interaction latency is aggregated per interaction with a bounded 200-interaction sample and a p98 estimate.
- Added privacy-safe runtime counters for long-task time, slow resources, JavaScript errors, unhandled promise rejections, resource load errors, and JS heap usage where the browser exposes it.
- Added a local health summary that distinguishes healthy, attention, and pending states instead of treating unavailable metrics as passing.
- Added bounded 5-second API probe timeouts and settled-result handling in Admin Quality Center so one stalled endpoint cannot hang the whole check.
- Loaded the same performance engine in the Admin Panel and synchronized the changed Admin and runtime assets to Android.

## Privacy
- No telemetry endpoint, fetch monkey-patching, URL storage, identifiers, or background reporting was added.
- Resource URLs are not retained; only aggregate counters are collected in memory for the current page.
- JS heap metrics are browser-dependent and remain unavailable where `performance.memory` is not exposed.

## Validation
- Added 3 focused runtime/quality-center tests covering CLS/INP aggregation, reliability counters, URL non-retention, and bounded API probes.
- Existing project checks are run separately; this report does not claim a production load test or real-user field validation.
- Configured the full test command to exit after all test files complete, preventing unrelated lingering handles from holding the runner open.
- No deployment performed.
