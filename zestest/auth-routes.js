// Admin login / logout / 2FA routes. Everything that decides "who is the admin" lives here, away from the rest.
//
//  POST   /admin/session            password (or team code) [+ {otp}]  ->  session token
//  DELETE /admin/session            log out this device
//  POST   /admin/session/revoke-all log out every device (owner only)
//  GET    /admin/audit              last 200 admin changes (owner only)
//  GET    /admin/2fa                {enabled}                                   (owner only)
//  POST   /admin/2fa/setup          new secret + otpauth:// link (valid 10 min)  (owner only)
//  POST   /admin/2fa/enable {code}  turn 2FA on after one correct code           (owner only)
//  POST   /admin/2fa/disable {code} turn it off (needs a current code)           (owner only)
//  POST   /admin/2fa/backup-codes {code}  8 new one-time backup codes (needs a current code)  (owner only)
import { mintSession, openSession, revokeSession, revokeAll, listSessions, revokeSessionById, seal, unseal, isOwnerCred, SESSION_LIMITS } from './session.js';
import { newSecret, verifyTotp, otpauthUri } from './totp.js';
import { rlPeek, rlHit, rlClaim, rlReset } from './limiter.js';
import { jsonResponse as json } from './cors.js';
import { tgAlert } from './monitor.js';
import { reauthOk } from './guard.js';
import { LIMITS } from './limits.js';
import { readAudit } from './admin-audit.js';

// ---- backup codes: 8 one-time codes (xxxxx-xxxxx) for a lost phone. Only their SHA-256 is stored; each is used once.
const BC_RE = /^[a-f0-9]{10}$/;
const bcNorm = (c) => String(c == null ? '' : c).toLowerCase().replace(/[\s-]/g, '');
const bcHash = async (c) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode('zest-2fa-bc:' + bcNorm(c))))].map((x) => x.toString(16).padStart(2, '0')).join('');
async function newBackupCodes() {
    const codes = Array.from({ length: LIMITS.BACKUP_CODES }, () => {
        const h = [...crypto.getRandomValues(new Uint8Array(5))].map((x) => x.toString(16).padStart(2, '0')).join('');
        return h.slice(0, 5) + '-' + h.slice(5);
    });
    return { codes, hashes: await Promise.all(codes.map(bcHash)) };
}

const bearer = (request) => request.headers.get('Authorization') || '';
const sessionToken = (auth) => (/^Bearer\s+(zs_\S+)$/i.exec(auth) || [])[1];

async function ownerSession(env, auth) {
    const t = sessionToken(auth);
    const cred = t && env.ADMIN_PASSWORD ? await openSession(env, t) : null;
    return cred && isOwnerCred(env, cred) ? cred : null;
}

export async function twofaEnabled(env) {
    return !!(await env.ZEST.get('2fa:cfg'));
}

// one OTP check shared by login and disable: wrong codes are counted and lock after 8 in 15 minutes;
// a code that was already used is refused (replay); the "used" mark is taken atomically in the Durable Object,
// so two parallel requests with the same code cannot both pass
async function checkOtp(env, code, now = Date.now()) {
    if ((await rlPeek(env, 'otpf')) >= 8) return 'locked';
    const cfg = await env.ZEST.get('2fa:cfg', 'json');
    if (!cfg) return 'ok';
    if (BC_RE.test(bcNorm(code))) {
        const h = await bcHash(code);
        // the claim is atomic: two parallel requests with the same backup code cannot both pass
        if ((cfg.bc || []).includes(h) && (await rlClaim(env, 'bc:' + h, 1, 31536000)).ok) {
            await env.ZEST.put('2fa:cfg', JSON.stringify({ ...cfg, bc: cfg.bc.filter((x) => x !== h) }));
            return 'ok';
        }
        await rlHit(env, 'otpf', 900);
        return 'bad';
    }
    const step = await verifyTotp(await unseal(env, cfg.s), code, now);
    if (step === null || step <= (cfg.last || 0)) {
        await rlHit(env, 'otpf', 900);
        return 'bad';
    }
    if (!(await rlClaim(env, 'otpc', step, 300)).ok) {
        await rlHit(env, 'otpf', 900);
        return 'bad';
    }
    await env.ZEST.put('2fa:cfg', JSON.stringify({ ...cfg, last: step }));
    return 'ok';
}

// probe(cred) asks the real auth layers whether this credential is valid (and counts failed attempts)
// Telegram heads-up when the admin signs in from an IP not seen in the last 7 days (tgAlert de-duplicates per key).
// Only a short hash of the IP is used as the key and the message shows the country, never the address itself.
async function newIpAlert(request, env) {
    try {
        const ip = request.headers.get('CF-Connecting-IP') || '';
        if (!ip) return;
        const d = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('zest-login:' + ip));
        const h = [...new Uint8Array(d)].slice(0, 6).map(x => x.toString(16).padStart(2, '0')).join('');
        const cc = (request.cf && request.cf.country) || '??';
        await tgAlert(env, 'login-ip:' + h, `🔐 Admin login from a new device/network (country ${cc}, id ${h}). If this was not you, run "log out everywhere" in the admin panel and change ADMIN_PASSWORD.`);
    }
    catch (e) { }
}

// last successful / failed login, shown in the admin panel (country + time only, never the IP itself)
async function noteLogin(env, request, ok) {
    try {
        const cur = (await env.ZEST.get('login:last', 'json')) || {};
        cur[ok ? 'ok' : 'fail'] = { t: Date.now(), cc: (request.cf && request.cf.country) || '??' };
        await env.ZEST.put('login:last', JSON.stringify(cur));
    }
    catch (e) { }
}

export async function authRoutes(request, env, path, m, probe) {
    const auth = bearer(request);

    if (path === '/admin/session' && m === 'POST') {
        if (!env.ADMIN_PASSWORD)
            return json({ error: 'ADMIN_PASSWORD missing' }, 500);
        // opt-in strict mode: no login until SESSION_SECRET is set (otherwise it is derived from the password)
        if (env.REQUIRE_SECRETS && !env.SESSION_SECRET)
            return json({ error: 'SESSION_SECRET missing' }, 500);
        // LOGIN_LIMITER (10 / min per IP) is the strict one; ADMIN_LIMITER is the fallback if it is not deployed yet
        const lim = env.LOGIN_LIMITER || env.ADMIN_LIMITER;
        if (lim && !(await lim.limit({ key: 'login:' + (request.headers.get('CF-Connecting-IP') || 'x') })).success)
            return json({ error: 'slow down' }, 429);
        const cred = auth.replace(/^Bearer\s+/i, '');
        if (!cred || /^zs_/.test(cred))
            return json({ error: 'unauthorized' }, 401);
        // progressive lockout per IP: after 5 wrong passwords in a day the IP is locked for 1 min, then 2, 4, 8 ... (max 24 h)
        const ip = request.headers.get('CF-Connecting-IP') || 'x';
        if ((await rlPeek(env, 'lk:' + ip)) > 0)
            return json({ error: 'too many attempts' }, 429);
        const probed = await probe(cred);
        if (probed.status !== 200) {
            if (probed.status === 401) {
                const n = (await rlHit(env, 'lf:' + ip, LIMITS.FAIL_WINDOW_S)).count;
                if (n >= LIMITS.LOGIN_FAILS_BEFORE_LOCK)
                    await rlHit(env, 'lk:' + ip, Math.min(LIMITS.LOCK_MAX_S, LIMITS.LOCK_BASE_S * 2 ** Math.min(n - LIMITS.LOGIN_FAILS_BEFORE_LOCK, 11)));
                await noteLogin(env, request, false);
            }
            const j = await probed.json().catch(() => ({}));
            return json({ error: j.error || 'unauthorized' }, probed.status);
        }
        if (isOwnerCred(env, cred) && await twofaEnabled(env)) {
            const b = await request.json().catch(() => ({}));
            if (!b.otp)
                return json({ error: 'otp_required' }, 401);
            const r = await checkOtp(env, b.otp);
            if (r === 'locked')
                return json({ error: 'too many attempts' }, 429);
            if (r !== 'ok')
                return json({ error: 'bad_otp' }, 401);
        }
        await rlReset(env, 'lf:' + ip);
        await noteLogin(env, request, true);
        await newIpAlert(request, env);
        return json({ token: await mintSession(env, cred, Date.now(), { ua: request.headers.get('User-Agent') || '', cc: request.cf && request.cf.country }), expires_in: SESSION_LIMITS.IDLE_MS / 1000, max_age: SESSION_LIMITS.MAX_MS / 1000 });
    }

    // Rotate the current bearer token without forcing a password/2FA round-trip. The old token is revoked.
    if (path === '/admin/session/rotate' && m === 'POST') {
        const old = sessionToken(auth);
        const cred = old && await openSession(env, old);
        if (!cred) return json({ error: 'unauthorized' }, 401);
        const token = await mintSession(env, cred, Date.now(), { ua: request.headers.get('User-Agent') || '', cc: request.cf && request.cf.country });
        await revokeSession(env, old);
        return json({ token, expires_in: SESSION_LIMITS.IDLE_MS / 1000, max_age: SESSION_LIMITS.MAX_MS / 1000 });
    }

    // Device/session inventory is owner-only; revoke-by-id never exposes a bearer token.
    if (path === '/admin/sessions' && m === 'GET') {
        if (!(await ownerSession(env, auth))) return json({ error: 'unauthorized' }, 401);
        return json(await listSessions(env, sessionToken(auth)));
    }
    const revokeMatch = /^\/admin\/sessions\/([A-Za-z0-9_-]{16})$/.exec(path);
    if (revokeMatch && m === 'DELETE') {
        if (!(await ownerSession(env, auth))) return json({ error: 'unauthorized' }, 401);
        return json({ ok: await revokeSessionById(env, revokeMatch[1]) });
    }

    if (path === '/admin/last-login' && m === 'GET') {
        if (!(await ownerSession(env, auth)))
            return json({ error: 'unauthorized' }, 401);
        return json((await env.ZEST.get('login:last', 'json')) || {});
    }

    if (path === '/admin/audit' && m === 'GET') {
        if (!(await ownerSession(env, auth)))
            return json({ error: 'unauthorized' }, 401);
        return json(await readAudit(env));
    }

    if (path === '/admin/session' && m === 'DELETE') {
        const t = sessionToken(auth);
        if (t)
            await revokeSession(env, t);
        return json({ ok: true });
    }

    if (path === '/admin/session/revoke-all' && m === 'POST') {
        const oc = await ownerSession(env, auth);
        if (!oc)
            return json({ error: 'unauthorized' }, 401);
        if (!reauthOk(request, oc))
            return json({ error: 'reauth_required' }, 428);
        return json({ ok: true, revoked: await revokeAll(env) });
    }

    if (path.startsWith('/admin/2fa')) {
        if (!(await ownerSession(env, auth)))
            return json({ error: 'unauthorized' }, 401);
        if (path === '/admin/2fa' && m === 'GET')
            return json({ enabled: await twofaEnabled(env) });
        const b = m === 'POST' ? await request.json().catch(() => ({})) : {};
        if (path === '/admin/2fa/setup' && m === 'POST') {
            if (await twofaEnabled(env))
                return json({ error: 'already enabled' }, 409);
            const secret = newSecret();
            await env.ZEST.put('2fa:pending', await seal(env, secret), { expirationTtl: 600 });
            return json({ secret, uri: otpauthUri(secret) });
        }
        if (path === '/admin/2fa/enable' && m === 'POST') {
            const p = await env.ZEST.get('2fa:pending');
            if (!p)
                return json({ error: 'expired' }, 410);
            if ((await rlPeek(env, 'otpf')) >= 8)
                return json({ error: 'too many attempts' }, 429);
            const secret = await unseal(env, p);
            const step = await verifyTotp(secret, b.code);
            if (step === null) {
                await rlHit(env, 'otpf', 900);
                return json({ error: 'bad_otp' }, 401);
            }
            const bc = await newBackupCodes();
            await env.ZEST.put('2fa:cfg', JSON.stringify({ s: await seal(env, secret), last: step, bc: bc.hashes }));
            await env.ZEST.delete('2fa:pending');
            return json({ ok: true, backup_codes: bc.codes }); // shown once; only the hashes are kept
        }
        if (path === '/admin/2fa/disable' && m === 'POST') {
            const r = await checkOtp(env, b.code);
            if (r === 'locked')
                return json({ error: 'too many attempts' }, 429);
            if (r !== 'ok')
                return json({ error: 'bad_otp' }, 401);
            await env.ZEST.delete('2fa:cfg');
            return json({ ok: true });
        }
        if (path === '/admin/2fa/backup-codes' && m === 'POST') {
            if (!(await twofaEnabled(env)))
                return json({ error: 'not enabled' }, 409);
            const r = await checkOtp(env, b.code);
            if (r === 'locked')
                return json({ error: 'too many attempts' }, 429);
            if (r !== 'ok')
                return json({ error: 'bad_otp' }, 401);
            const cfg = await env.ZEST.get('2fa:cfg', 'json');
            const bc = await newBackupCodes();
            await env.ZEST.put('2fa:cfg', JSON.stringify({ ...cfg, bc: bc.hashes }));
            return json({ ok: true, backup_codes: bc.codes });
        }
    }
    return null;
}
