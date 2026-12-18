# Admin Notifications & Automation — Phase 5 (v229)

## Included
- Owner-only Notification Center tab in the classic Admin Panel.
- Read-only health checks using the existing `/health` endpoint.
- Admin activity digest using the existing owner-authorized `/admin/audit` endpoint.
- Optional browser notifications after the user explicitly grants permission.
- Five-minute refresh while the admin panel is open (user can disable it).
- CSV export of the latest health alert snapshot.
- Arabic/English runtime labels and responsive/reduced-motion styling.
- Mirrored admin assets in `android/app/src/main/assets/public/`.

## Boundaries
- No Worker routes, secrets, database schema, or scheduled jobs were added or changed.
- Browser notification preferences are local to the current browser profile.
- Automatic checks run only while the admin panel is open and the session exists; this is not background/server-side monitoring.
- The existing publish/subscriber notification flow remains unchanged.
- Protected legacy `admin.css` and the reference ZIP were not modified.

## Verification
- `python3 tools/check.py`: passed.
- `python3 tools/check-architecture.py`: passed after recording the intentional Android asset snapshot update.
- `node --check` for changed admin scripts: passed.
- Focused tests: 15 passed, 0 failed.
- Full `npm test`: did not complete within the execution time limit; it reached test 290 before timeout.
- `npm run lint:strict`: unavailable because ESLint is not installed in this environment.
