// Web push: VAPID private material is sealed at rest with the session key; endpoints remain in KV.
import { seal, unsealWithSecret } from '../session.js';

const enc = new TextEncoder();
const b64u = (buf) => {
    let s = '';
    for (const b of new Uint8Array(buf))
        s += String.fromCharCode(b);
    return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};
const b64uJson = (o) => b64u(enc.encode(JSON.stringify(o)));

// push endpoints must belong to a real browser push service
const PUSH_HOSTS = ['fcm.googleapis.com', 'android.googleapis.com', 'updates.push.services.mozilla.com'];
const PUSH_SUFFIX = ['.push.services.mozilla.com', '.push.apple.com', '.notify.windows.com'];
export function pushHostOk(u) {
    try {
        const h = new URL(u).hostname.toLowerCase();
        return PUSH_HOSTS.includes(h) || PUSH_SUFFIX.some((x) => h.endsWith(x));
    }
    catch (e) {
        return false;
    }
}
// ---------- VAPID ----------
export async function vapid(env) {
    const currentSecret = env.SESSION_SECRET || env.ADMIN_PASSWORD;
    if (!currentSecret) throw new Error('session secret required to protect VAPID private key');
    const saved = await env.ZEST.get('vapid:v3', 'json');
    if (saved && saved.pub && saved.jwk_sealed) {
        try {
            return { pub: saved.pub, jwk: JSON.parse(await unsealWithSecret(env, saved.jwk_sealed, currentSecret)) };
        }
        catch (e) {
            if (!env.SESSION_SECRET_PREV) throw new Error('VAPID key cannot be decrypted; retain the previous SESSION_SECRET');
            let jwk;
            try { jwk = JSON.parse(await unsealWithSecret(env, saved.jwk_sealed, env.SESSION_SECRET_PREV)); }
            catch { throw new Error('VAPID key cannot be decrypted with current or previous session secret'); }
            // Re-seal lazily with the current key after SESSION_SECRET rotation.
            await env.ZEST.put('vapid:v3', JSON.stringify({ v: 3, pub: saved.pub, jwk_sealed: await seal(env, JSON.stringify(jwk)) }));
            return { pub: saved.pub, jwk };
        }
    }
    // One-time migration from the old plaintext private JWK.
    const legacy = await env.ZEST.get('vapid:v2', 'json');
    if (legacy && legacy.pub && legacy.jwk) {
        await env.ZEST.put('vapid:v3', JSON.stringify({ v: 3, pub: legacy.pub, jwk_sealed: await seal(env, JSON.stringify(legacy.jwk)) }));
        await env.ZEST.delete('vapid:v2');
        return legacy;
    }
    const kp = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
    const pub = b64u(await crypto.subtle.exportKey('raw', kp.publicKey));
    const jwk = await crypto.subtle.exportKey('jwk', kp.privateKey);
    await env.ZEST.put('vapid:v3', JSON.stringify({ v: 3, pub, jwk_sealed: await seal(env, JSON.stringify(jwk)) }));
    return { pub, jwk };
}
async function vapidHeader(env, endpoint) {
    const v = await vapid(env);
    const key = await crypto.subtle.importKey('jwk', v.jwk, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']);
    const head = b64uJson({ typ: 'JWT', alg: 'ES256' });
    const claims = b64uJson({
        aud: new URL(endpoint).origin,
        exp: Math.floor(Date.now() / 1000) + 12 * 3600,
        sub: env.VAPID_SUBJECT || 'mailto:admin@example.com',
    });
    const sig = await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, key, enc.encode(head + '.' + claims));
    return `vapid t=${head}.${claims}.${b64u(sig)}, k=${v.pub}`;
}
export async function subKey(endpoint) {
    const h = await crypto.subtle.digest('SHA-256', enc.encode(endpoint));
    return 'sub:' + b64u(h);
}

// push with no payload: the service worker asks /latest for the text.
// A 429 or a 5xx from the push service (or a network error) is tried again, waiting 0.4 s then 1.2 s (the Retry-After
// header is honoured up to 3 s). Any other status is final: 2xx = sent, 404/410 = the subscription is gone.
// Returns the last HTTP status; throws only when the network failed on every attempt.
export const PUSH_RETRY_MS = [400, 1200];
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
export async function sendPush(env, sub, delays = PUSH_RETRY_MS, sleep = wait) {
    for (let i = 0; ; i++) {
        let st = 0, ra = 0;
        try {
            const r = await fetch(sub.endpoint, {
                method: 'POST',
                headers: { Authorization: await vapidHeader(env, sub.endpoint), TTL: '86400', Urgency: 'normal', 'Content-Length': '0' },
            });
            st = r.status;
            if (st !== 429 && st < 500)
                return st;
            ra = parseInt(r.headers.get('Retry-After') || '0', 10) || 0;
        }
        catch (e) {
            if (i >= delays.length)
                throw e;
        }
        if (i >= delays.length)
            return st;
        await sleep(ra > 0 ? Math.min(ra * 1000, 3000) : delays[i]);
    }
}
