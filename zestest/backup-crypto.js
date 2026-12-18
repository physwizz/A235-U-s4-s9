// Encrypted R2 backups. AES-256-GCM authenticates both confidentiality and integrity.
// New backups require a dedicated BACKUP_KEY. BACKUP_KEY_PREVIOUS is decrypt-only
// and exists solely for key rotation; it is never used to encrypt new backups.
const enc = new TextEncoder();
const dec = new TextDecoder();
const toB64 = (u8) => { let s = ''; for (const b of u8) s += String.fromCharCode(b); return btoa(s); };
const fromB64 = (t) => {
    if (typeof t !== 'string' || !/^[A-Za-z0-9+/]*={0,2}$/.test(t)) throw new Error('invalid backup encoding');
    return Uint8Array.from(atob(t), (c) => c.charCodeAt(0));
};

export const backupSecret = (env) => {
    const secret = String(env.BACKUP_KEY || '');
    if (secret.length < 32) throw new Error('BACKUP_KEY must be configured with at least 32 characters');
    return secret;
};

async function key(secret, version = 2) {
    const mac = await crypto.subtle.importKey('raw', enc.encode(String(secret)), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    const raw = await crypto.subtle.sign('HMAC', mac, enc.encode(version === 1 ? 'zest-backup-aes-v1' : 'zest-backup-aes-v2'));
    return crypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt']);
}
async function keyId(secret) {
    const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(String(secret))));
    return [...digest.slice(0, 8)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

export async function encryptBackup(secret, plaintext) {
    if (String(secret || '').length < 32) throw new Error('BACKUP_KEY must be at least 32 characters');
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const aad = enc.encode('project-zest-backup:v2');
    const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData: aad, tagLength: 128 }, await key(secret), enc.encode(plaintext)));
    return JSON.stringify({ zest_backup: 2, alg: 'AES-256-GCM', kid: await keyId(secret), iv: toB64(iv), data: toB64(ct) });
}

// Supports v2 (current + previous key) and v1 encrypted archives for migration.
// Plaintext archives are rejected by default; pass allowLegacyPlain only for an explicit offline migration.
export async function decryptBackup(secret, fileText, previousSecrets = [], { allowLegacyPlain = false } = {}) {
    const f = JSON.parse(fileText);
    if (!f || (f.zest_backup !== 1 && f.zest_backup !== 2)) {
        if (!allowLegacyPlain) throw new Error('unencrypted legacy backup refused; use --allow-legacy-plain only for a trusted offline migration');
        return f;
    }
    const candidates = [secret, ...previousSecrets].filter((s) => typeof s === 'string' && s.length > 0);
    if (!candidates.length) throw new Error('set BACKUP_KEY (and BACKUP_KEY_PREVIOUS when rotating)');
    const iv = fromB64(f.iv), data = fromB64(f.data);
    for (const candidate of candidates) {
        if (f.zest_backup === 2 && candidate.length < 32) continue;
        if (f.zest_backup === 2 && f.kid && await keyId(candidate) !== f.kid) continue;
        try {
            const params = { name: 'AES-GCM', iv, tagLength: 128 };
            if (f.zest_backup === 2) params.additionalData = enc.encode('project-zest-backup:v2');
            const pt = await crypto.subtle.decrypt(params, await key(candidate, f.zest_backup === 1 ? 1 : 2), data);
            return JSON.parse(dec.decode(pt));
        } catch { /* try the previous key */ }
    }
    throw new Error('backup authentication failed: wrong key or corrupted file');
}
