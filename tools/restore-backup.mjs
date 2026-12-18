#!/usr/bin/env node
// Turn a backup file from R2 into a KV bulk-upload file.
//
//   1. download:   npx wrangler r2 object get zest-backups/backup/zest-2026-12-02.json --file backup.json
//   2. convert:    BACKUP_KEY='...' node tools/restore-backup.mjs backup.json > kv.json
//                  BACKUP_KEY_PREVIOUS may be set temporarily when rotating keys.
//   3. look first: node tools/restore-backup.mjs backup.json --list      (key names only, nothing secret)
//   4. upload:     npx wrangler kv bulk put kv.json --namespace-id <your ZEST namespace id>
//
// Nothing is deleted: keys that exist are overwritten, keys that are not in the backup stay as they are.
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { decryptBackup } from '../zestest/backup-crypto.js';

export async function toBulk(fileText, secret, previousSecrets = [], options = {}) {
    const b = await decryptBackup(secret, fileText, previousSecrets, options);
    if (!b || !b.kv || typeof b.kv !== 'object' || Array.isArray(b.kv)) throw new Error('not a Project Zest backup');
    if (b.format !== undefined && (b.format !== 'project-zest-kv-backup' || b.version !== 1)) throw new Error('unsupported Project Zest backup format');
    if (b.format !== undefined && (typeof b.date !== 'string' || !Number.isFinite(Date.parse(b.date)))) throw new Error('backup timestamp is invalid');
    const entries = Object.entries(b.kv);
    if (entries.length > 20000) throw new Error('backup exceeds the 20000-key restore safety limit');
    if (b.count !== undefined && (!Number.isSafeInteger(b.count) || b.count !== entries.length)) throw new Error('backup key count does not match its contents');
    const rows = entries.map(([key, value]) => {
        if (typeof key !== 'string' || !/^[a-zA-Z0-9:_-]{1,180}$/.test(key)) throw new Error('backup contains an invalid KV key');
        if (typeof value !== 'string' || value.length > 1024 * 1024) throw new Error('backup contains an invalid or oversized KV value');
        return { key, value };
    });
    return rows;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
    const [file, ...flags] = process.argv.slice(2);
    const listOnly = flags.includes('--list');
    const allowLegacyPlain = flags.includes('--allow-legacy-plain');
    const verifyOnly = flags.includes('--verify');
    if (!file) {
        console.error('usage: BACKUP_KEY=... [BACKUP_KEY_PREVIOUS=...] node tools/restore-backup.mjs <backup.json> [--list|--verify] [--allow-legacy-plain]');
        process.exit(2);
    }
    try {
        const secret = process.env.BACKUP_KEY || '';
        const previous = [process.env.BACKUP_KEY_PREVIOUS || ''];
        const rows = await toBulk(readFileSync(file, 'utf8'), secret, previous, { allowLegacyPlain });
        if (listOnly || verifyOnly) {
            for (const r of rows) console.log(r.key);
            console.error((verifyOnly ? 'verified: ' : '') + rows.length + ' keys');
        }
        else
            process.stdout.write(JSON.stringify(rows));
    }
    catch (e) {
        console.error('restore failed: ' + e.message);
        process.exit(1);
    }
}
