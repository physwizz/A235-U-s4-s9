# Advanced Backup & Recovery Center — Phase 8 (v232)

## Added to Admin Tools
- Local browser backup vault using IndexedDB (keeps backups on the current browser/device only).
- Create a checksummed snapshot and download the JSON export in one action.
- Verify an individual snapshot or verify all stored snapshots.
- Compare two verified snapshots and report added, removed, changed, and unchanged releases.
- Retention policy for the newest 7, 14, or 30 local snapshots; default is 14.
- Download or delete an individual local snapshot.
- Standalone core helpers are covered by focused Node tests.

## Important boundaries
- This vault is local to the current browser profile and is not cloud storage or a shared team backup.
- The existing encrypted R2/KV daily backup remains separate. No R2 listing, deletion, or restore endpoint was added to the admin UI.
- Existing JSON restore flow from Phase 7 remains unchanged; suggestions remain export-only.
- No automatic deployment was performed.

## Files
- `admin-backup-center.js`
- `admin-backup-center-core.js`
- `admin-backup-center.css`
- `tests/admin-backup-center.test.mjs`
- `admin.html` loads the new stylesheet and module.
- Matching web assets are mirrored to `android/app/src/main/assets/public/` and the Android asset snapshot was refreshed.

## Validation
- `node --check` on the updated admin scripts: passed.
- `node --test tests/admin-backup-center.test.mjs`: 4/4 passed.
- `python3 tools/check.py`: passed (existing informational i18n coverage note remains).
- `python3 tools/check-architecture.py`: passed; 58 Worker modules, no known circular groups, Android snapshot matches.
- `python3 tools/build.py --bump`: version set to 232 and cache hashes refreshed.

## Protected originals
The protected v225 archive and standalone `admin.css` were not edited. All changes were made in a separate working copy based on v231.
