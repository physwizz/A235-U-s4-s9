// Admin sessions.
//
// Old design: a stateless AES token that carried the real password inside it, with a key derived from the
// password itself. A leaked token could not be revoked and, because it slid forward on every call, never expired.
//
// New design: the token ("zs_" + 192 random bits) is only a lookup key. The server keeps the session in KV:
//   - the credential, encrypted with a key derived from SESSION_SECRET (falls back to ADMIN_PASSWORD),
//   - an absolute lifetime (MAX_MS) that sliding renewal can never extend,
//   - an idle timeout (IDLE_MS).
// Deleting the KV record revokes the session at once ("log out" / "log out everywhere").
//
// Owner sessions do not store the password at all: they store a short fingerprint of it ("pf"). The password is
// read from the Worker secret when the session is used, so a copy of KV (or of SESSION_SECRET) never contains it,
// and changing ADMIN_PASSWORD or SESSION_SECRET ends every owner session at once.
// Team-member sessions still keep their (revocable) team code sealed with AES-GCM.
// Only a SHA-256 of the token is used as the KV key, so reading KV does not reveal usable tokens.

const IDLE_MS = 15 * 60 * 1000;      // no activity for this long -> expired
const MAX_MS = 8 * 3600 * 1000;      // hard limit, even with constant activity
const TOUCH_MS = 60 * 1000;          // refresh "last seen" at most once a minute (saves KV writes)
const PREFIX = 'sess:';
// Most sessions that can be open at once (owner + team members together). A new login beyond this ends the oldest ones.
// Override with the MAX_SESSIONS variable. KV listings are eventually consistent, so the cap is approximate by a session or two.
const MAX_SESSIONS = 10;

const enc = new TextEncoder();
const dec = new TextDecoder();

const b64 = (u8) => { let t = ''; for (const b of u8) t += String.fromCharCode(b); return btoa(t).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); };
const unb64 = (t) => Uint8Array.from(atob(t.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));

// Key rotation: put the NEW value in SESSION_SECRET and the OLD one in SESSION_SECRET_PREV. New data is sealed with the
// new key; old data (2FA secret, team-member sessions, owner sessions) still opens with the old one. Delete
// SESSION_SECRET_PREV once the old sessions have expired (8 hours) and 2FA has been re-enabled or re-sealed.
async function aesKey(env, secret = env.SESSION_SECRET || env.ADMIN_PASSWORD) {
    if (!secret) throw new Error('no session secret');
    // HMAC as a small KDF with a fixed label, so the AES key is not the bare hash of the password
    const mac = await crypto.subtle.importKey('raw', enc.encode(String(secret)), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    const raw = await crypto.subtle.sign('HMAC', mac, enc.encode('zest-session-aes-v2'));
    return crypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt']);
}

async function kvKey(tok) {
    const h = await crypto.subtle.digest('SHA-256', enc.encode(tok));
    return PREFIX + b64(new Uint8Array(h)).slice(0, 32);
}

const validShape = (tok) => typeof tok === 'string' && /^zs_[A-Za-z0-9_-]{32}$/.test(tok);

const safeEq = (a, b) => {
    const x = enc.encode(String(a)), y = enc.encode(String(b));
    let d = x.length ^ y.length;
    for (let i = 0; i < Math.max(x.length, y.length); i++) d |= (x[i] || 0) ^ (y[i] || 0);
    return d === 0;
};

// AES-GCM seal / unseal of a short string (also used for the 2FA secret)
export async function seal(env, text) {
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, await aesKey(env), enc.encode(text)));
    const blob = new Uint8Array(12 + ct.length);
    blob.set(iv);
    blob.set(ct, 12);
    return b64(blob);
}
export async function unsealWithSecret(env, sealed, secret) {
    const blob = unb64(sealed);
    return dec.decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: blob.slice(0, 12) }, await aesKey(env, secret), blob.slice(12)));
}
export async function unseal(env, sealed) {
    try {
        return await unsealWithSecret(env, sealed, env.SESSION_SECRET || env.ADMIN_PASSWORD);
    }
    catch (e) {
        if (!env.SESSION_SECRET_PREV) throw e;
        return unsealWithSecret(env, sealed, env.SESSION_SECRET_PREV);
    }
}

// short fingerprint of the current password + session secret (not reversible, never leaves the Worker)
async function pwFingerprint(env, secret = env.SESSION_SECRET) {
    const mac = await crypto.subtle.importKey('raw', enc.encode(String(env.ADMIN_PASSWORD)), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    const out = await crypto.subtle.sign('HMAC', mac, enc.encode('zest-owner-pf-v1:' + String(secret || '')));
    return b64(new Uint8Array(out)).slice(0, 22);
}

export const isOwnerCred = (env, cred) => !!env.ADMIN_PASSWORD && safeEq(cred, env.ADMIN_PASSWORD);

export async function mintSession(env, cred, now = Date.now(), meta = {}) {
    const tok = 'zs_' + b64(crypto.getRandomValues(new Uint8Array(24)));
    const rec = isOwnerCred(env, cred)
        ? { k: 'o', pf: await pwFingerprint(env), t0: now, seen: now }
        : { c: await seal(env, cred), t0: now, seen: now };
    // Non-secret device metadata enables owner-side session management. Never store the IP address.
    rec.sid = b64(crypto.getRandomValues(new Uint8Array(12)));
    rec.ua = String(meta.ua || '').slice(0, 180);
    rec.cc = /^[A-Z]{2}$/.test(String(meta.cc || '')) ? String(meta.cc) : ''; 
    const key = await kvKey(tok);
    await env.ZEST.put(key, JSON.stringify(rec), { expirationTtl: Math.ceil(MAX_MS / 1000) });
    await enforceSessionCap(env, key);
    return tok;
}

// keep at most MAX_SESSIONS records: the oldest (by login time) are deleted. Never fails a login.
async function enforceSessionCap(env, keep) {
    try {
        const cap = Math.max(1, parseInt(env.MAX_SESSIONS, 10) || MAX_SESSIONS);
        const rows = [];
        let cursor;
        do {
            const r = await env.ZEST.list({ prefix: PREFIX, cursor, limit: 1000 });
            for (const k of r.keys) {
                if (k.name === keep) continue;
                const rec = await env.ZEST.get(k.name, 'json').catch(() => null);
                rows.push({ name: k.name, t0: rec && rec.t0 || 0 });
            }
            cursor = r.list_complete ? null : r.cursor;
        } while (cursor);
        const extra = rows.length + 1 - cap;
        if (extra > 0) {
            rows.sort((a, b) => a.t0 - b.t0);
            await Promise.all(rows.slice(0, extra).map((x) => env.ZEST.delete(x.name)));
        }
    }
    catch (e) { }
}

// returns the credential, or null if the token is unknown, expired or revoked
export async function openSession(env, tok, now = Date.now()) {
    if (!validShape(tok)) return null;
    try {
        const k = await kvKey(tok);
        const rec = await env.ZEST.get(k, 'json');
        if (!rec) return null;
        if (now - rec.t0 >= MAX_MS || now - rec.seen >= IDLE_MS) {
            await env.ZEST.delete(k);
            return null;
        }
        let cred;
        if (rec.k === 'o') {
            // owner: valid only while the password / session secret are the ones that created it
            if (!env.ADMIN_PASSWORD) return null;
            if (!safeEq(rec.pf, await pwFingerprint(env)) && !(env.SESSION_SECRET_PREV && safeEq(rec.pf, await pwFingerprint(env, env.SESSION_SECRET_PREV)))) return null;
            cred = env.ADMIN_PASSWORD;
        }
        else {
            if (typeof rec.c !== 'string') return null;
            cred = await unseal(env, rec.c);
        }
        if (now - rec.seen > TOUCH_MS) {
            const left = Math.max(60, Math.ceil((rec.t0 + MAX_MS - now) / 1000)); // never outlive the absolute limit
            await env.ZEST.put(k, JSON.stringify({ ...rec, seen: now }), { expirationTtl: left });
        }
        return cred;
    }
    catch (e) {
        return null;
    }
}

// Return only safe metadata; credentials, fingerprints, KV keys and bearer tokens never leave the Worker.
export async function listSessions(env, currentToken = '') {
    const currentKey = currentToken ? await kvKey(currentToken) : '';
    const out = [];
    let cursor;
    do {
        const page = await env.ZEST.list({ prefix: PREFIX, cursor, limit: 1000 });
        for (const item of page.keys) {
            const rec = await env.ZEST.get(item.name, 'json').catch(() => null);
            if (!rec || !rec.sid || !Number.isFinite(rec.t0) || !Number.isFinite(rec.seen)) continue;
            out.push({ id: rec.sid, createdAt: rec.t0, lastSeen: rec.seen, device: rec.ua || '', country: rec.cc || '', current: item.name === currentKey });
        }
        cursor = page.list_complete ? null : page.cursor;
    } while (cursor);
    return out.sort((a, b) => b.lastSeen - a.lastSeen);
}

export async function revokeSessionById(env, sid) {
    if (typeof sid !== 'string' || !/^[A-Za-z0-9_-]{16}$/.test(sid)) return false;
    let cursor;
    do {
        const page = await env.ZEST.list({ prefix: PREFIX, cursor, limit: 1000 });
        for (const item of page.keys) {
            const rec = await env.ZEST.get(item.name, 'json').catch(() => null);
            if (rec && rec.sid === sid) { await env.ZEST.delete(item.name); return true; }
        }
        cursor = page.list_complete ? null : page.cursor;
    } while (cursor);
    return false;
}

export async function revokeSession(env, tok) {
    if (!validShape(tok)) return false;
    await env.ZEST.delete(await kvKey(tok));
    return true;
}

// log out everywhere: every device, including the one that asked
export async function revokeAll(env) {
    let n = 0, cursor;
    do {
        const r = await env.ZEST.list({ prefix: PREFIX, cursor, limit: 1000 });
        await Promise.all(r.keys.map((k) => env.ZEST.delete(k.name)));
        n += r.keys.length;
        cursor = r.list_complete ? null : r.cursor;
    } while (cursor);
    return n;
}

export const SESSION_LIMITS = { IDLE_MS, MAX_MS, TOUCH_MS, MAX_SESSIONS };
