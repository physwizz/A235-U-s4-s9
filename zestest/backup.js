// Daily backup of KV to R2. Off unless an R2 bucket is bound as BACKUP (see wrangler.jsonc).
// Runs from the hourly cron but writes at most one file per day, and keeps the newest KEEP files.
// Skipped on purpose: rate-limit counters, sessions, the member-scan queue and the translation cache (all temporary).
// The file contains subscriber endpoints and the VAPID key, so it is encrypted (backup-crypto.js) and the bucket should stay private.
// Restore: tools/restore-backup.mjs
import { backupSecret, encryptBackup, decryptBackup } from './backup-crypto.js';

const KEEP = 14;
const MAX_KEYS = 20000;
const SKIP = /^(rl|rls|rlg|rlt|dlc|sess|mem|trc):/;

export async function backupToR2(env, now = new Date()) {
    if (!env.BACKUP || !env.ZEST) return { skipped: 'no BACKUP binding' };
    const secret = backupSecret(env); // fail closed: never write plaintext backups
    const key = 'backup/zest-' + now.toISOString().slice(0, 10) + '.json';
    if (await env.BACKUP.head(key)) return { skipped: 'already done today' };

    // Enumerate the complete namespace before reading. Never silently publish a partial backup.
    const names = new Set();
    let cursor;
    do {
        const r = await env.ZEST.list({ cursor, limit: 1000 });
        if (!r || !Array.isArray(r.keys)) throw new Error('backup KV listing failed');
        for (const item of r.keys) {
            if (!item || typeof item.name !== 'string') throw new Error('backup KV listing returned an invalid key');
            if (!SKIP.test(item.name)) names.add(item.name);
        }
        if (names.size > MAX_KEYS) throw new Error(`backup exceeds safety limit of ${MAX_KEYS} persistent KV keys`);
        if (r.list_complete === false) {
            if (!r.cursor || r.cursor === cursor) throw new Error('backup KV listing pagination incomplete');
            cursor = r.cursor;
        } else cursor = null;
    } while (cursor);

    const data = {};
    const orderedNames = [...names].sort();
    for (let i = 0; i < orderedNames.length; i += 50) {
        const part = orderedNames.slice(i, i + 50);
        const vals = await Promise.all(part.map((n) => env.ZEST.get(n)));
        part.forEach((n, j) => {
            if (vals[j] == null) throw new Error(`backup changed during capture; missing KV value for ${n}`);
            data[n] = vals[j];
        });
    }
    const plain = JSON.stringify({ format: 'project-zest-kv-backup', version: 1, date: now.toISOString(), count: orderedNames.length, kv: data });
    const encrypted = await encryptBackup(secret, plain);
    // Verify the encrypted artifact before it becomes the retained recovery point.
    const verified = await decryptBackup(secret, encrypted);
    if (JSON.stringify(verified) !== plain) throw new Error('backup encryption verification failed');
    await env.BACKUP.put(key, encrypted, {
        httpMetadata: { contentType: 'application/json' },
        customMetadata: { format: 'project-zest-kv-backup', version: '1', count: String(orderedNames.length), createdAt: now.toISOString() },
    });

    // Retention is destructive: complete the full R2 inventory before deleting anything.
    const old = [];
    let c2;
    do {
        const r = await env.BACKUP.list({ prefix: 'backup/zest-', cursor: c2 });
        if (!r || !Array.isArray(r.objects)) throw new Error('backup retention listing failed');
        old.push(...r.objects.map((o) => o.key));
        if (r.truncated) {
            if (!r.cursor || r.cursor === c2) throw new Error('backup retention pagination incomplete');
            c2 = r.cursor;
        } else c2 = null;
    } while (c2);
    old.sort();
    const drop = old.slice(0, Math.max(0, old.length - KEEP));
    if (drop.length) await env.BACKUP.delete(drop);
    return { saved: key, keys: orderedNames.length, verified: true, deleted: drop.length };
}
