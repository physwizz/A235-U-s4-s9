// TOTP (RFC 6238, HMAC-SHA1, 6 digits, 30 s) for the owner's admin login. No dependencies: Web Crypto only.

const ALPHA = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

export function base32(u8) {
    let bits = 0, val = 0, out = '';
    for (const b of u8) {
        val = (val << 8) | b;
        bits += 8;
        while (bits >= 5) {
            out += ALPHA[(val >>> (bits - 5)) & 31];
            bits -= 5;
        }
    }
    if (bits) out += ALPHA[(val << (5 - bits)) & 31];
    return out;
}

export function unbase32(s) {
    const clean = String(s).toUpperCase().replace(/[\s=-]/g, '');
    const out = [];
    let bits = 0, val = 0;
    for (const ch of clean) {
        const i = ALPHA.indexOf(ch);
        if (i < 0) throw new Error('bad base32');
        val = (val << 5) | i;
        bits += 5;
        if (bits >= 8) {
            out.push((val >>> (bits - 8)) & 255);
            bits -= 8;
        }
    }
    return Uint8Array.from(out);
}

export const newSecret = () => base32(crypto.getRandomValues(new Uint8Array(20)));

export async function hotp(secretB32, counter, digits = 6) {
    const key = await crypto.subtle.importKey('raw', unbase32(secretB32), { name: 'HMAC', hash: 'SHA-1' }, false, ['sign']);
    const msg = new Uint8Array(8);
    new DataView(msg.buffer).setBigUint64(0, BigInt(counter));
    const h = new Uint8Array(await crypto.subtle.sign('HMAC', key, msg));
    const o = h[19] & 15;
    const bin = ((h[o] & 127) << 24) | (h[o + 1] << 16) | (h[o + 2] << 8) | h[o + 3];
    return String(bin % 10 ** digits).padStart(digits, '0');
}

export const stepOf = (now = Date.now()) => Math.floor(now / 30000);

// returns the matching time step (so the caller can refuse a replay of the same code), or null.
// Accepts one step either side for clock drift.
export async function verifyTotp(secretB32, code, now = Date.now()) {
    const c = String(code || '').replace(/\s/g, '');
    if (!/^\d{6}$/.test(c)) return null;
    const s = stepOf(now);
    let hit = null;
    for (const d of [0, -1, 1]) {
        // no early exit: same work whether or not a step matches
        if ((await hotp(secretB32, s + d)) === c && hit === null) hit = s + d;
    }
    return hit;
}

export const otpauthUri = (secret, account = 'admin', issuer = 'Project Zest') =>
    `otpauth://totp/${encodeURIComponent(issuer)}:${encodeURIComponent(account)}?secret=${secret}&issuer=${encodeURIComponent(issuer)}&algorithm=SHA1&digits=6&period=30`;
