# Admin Backup & Recovery — Phase 7 (v231)

## Included
- Browser admin exports now use a versioned `project-zest-admin-backup` envelope.
- The payload contains the current release list and suggestions snapshot.
- SHA-256 checksum is calculated over the serialized payload and verified on import.
- Legacy `{ date, releases, suggestions }` JSON exports remain importable.
- Import rejects files larger than 5 MiB, unsupported envelope versions, invalid checksums, more than 500 releases, and non-HTTPS release URLs.
- Before writes, the admin previews new, updated, unchanged, and suggestions counts and asks for confirmation.
- A fresh export is downloaded before applying any restore writes.
- The existing sequential restore behavior and partial-progress error reporting remain in place.

## Scope and limitations
- The browser restore applies releases only. Suggestions remain export-only because this admin API exposes no safe suggestion-write route.
- The encrypted R2/KV backup remains a separate server-side operational backup. It is not exposed as a browser restore control in this phase.
- No deployment was performed.

## Validation
- `node --check admin-plus.js`
- Focused admin backup, analytics, system intelligence, and notifications tests.
- `python3 tools/check.py`
- `python3 tools/check-architecture.py`
- Full `node --test` run reached 297 reported passing subtests but exceeded the execution time limit before the runner summary; therefore it is not reported as a complete pass.

## Protected originals
The original v225 archive and the standalone `admin.css` reference were not edited. All work was performed in a separate extraction of v230.
