# Backup & Recovery Hardening — v244

## Implemented
- Backup enumeration now requires a complete KV listing and valid pagination; it fails closed instead of silently truncating at the 20,000-key safety cap.
- Duplicate key names are de-duplicated and captured in deterministic sorted order.
- If a listed key disappears during capture, the backup is aborted rather than publishing a partial recovery point.
- Every encrypted backup is decrypted and compared with its source payload before it is written to R2.
- R2 objects carry non-secret format, version, count, and creation-time metadata.
- Retention deletion starts only after a complete R2 inventory; malformed or incomplete pagination aborts retention without deleting old backups.
- Restore validation checks the versioned format, timestamp, declared key count, maximum 20,000 keys, key syntax, and 1 MiB per-value limit. Legacy backup compatibility remains available under the existing explicit legacy rules.
- Added regression tests for over-limit data, disappearing KV keys, unsupported formats, and mismatched key counts.

## Verification
- Focused backup/recovery tests: 10/10 passed.
- Full suite and repository checks are recorded in the release handoff.

## Operational boundaries — not certified by local tests
- Cloudflare KV does not provide an atomic namespace snapshot; writes occurring while the backup is being captured can still produce a cross-key point-in-time inconsistency. The new checks prevent missing-key/truncated snapshots but do not create transactional consistency.
- A real R2-to-isolated-KV restore drill, including application smoke tests, still requires a separately provisioned staging namespace, R2 bucket binding, and secrets in the user's Cloudflare account. It was not run here.
- R2 backup remains optional and disabled until the `BACKUP` binding and dedicated `BACKUP_KEY` are configured.
- No deployment was performed.

## Protected originals
The protected v225 archive and protected standalone `admin.css` were not edited. Work was performed on a separate v243-derived copy.
