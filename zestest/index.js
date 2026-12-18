// zestest: ONE Worker = old zestest + worker2 + worker3 + zestchat.
// This file only wires the pieces together; each piece has its own file:
//   chain.js         how the bot / extras / core layers call each other (+ the table of who answers what)
//   auth-routes.js   login, logout, log out everywhere, 2FA
//   session.js       admin sessions in KV      totp.js   one-time codes      limiter.js  rate-limit counters
//   cors.js          CORS                      public-cache.js  30 s cache for the public GETs
//   monitor.js       /health and failure alerts        backup.js  daily KV -> R2 copy
//   parts/           core, extras, bot (Telegram), chat (WebSocket)
// Bindings: see wrangler.jsonc

import { botPart } from "./parts/bot.js";
import { chatPart } from "./parts/chat.js";
import { chain } from "./chain.js";
import { authRoutes, twofaEnabled } from "./auth-routes.js";
import { openSession, isOwnerCred } from "./session.js";
import { withCors, jsonResponse as json } from "./cors.js";
import { PUBLIC_PATHS, cacheGet, cachePut, cacheClear, withEtag } from "./public-cache.js";
import { VERSION } from "./version.js";
import { healthReport, recordCron, recordBackup, tgAlert, checkConfig } from "./monitor.js";
import { backupToR2 } from "./backup.js";
import { guardRequest, withRetryAfter } from "./guard.js";
import { auditAdmin, isAuditable } from "./admin-audit.js";
import { integrationHealth } from './integration-health.js';

export const ChatRoom = chatPart.ChatRoom;
export { RateLimiter } from "./limiter.js";

// Defense-in-depth headers for API responses. Static-site headers are defined in /_headers.
const SECURITY_HEADERS = Object.freeze({
    'Strict-Transport-Security': 'max-age=31536000; includeSubDomains',
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=(), payment=(), usb=(), interest-cohort=()',
    'Cross-Origin-Opener-Policy': 'same-origin',
    'Cross-Origin-Resource-Policy': 'same-origin',
    'Content-Security-Policy': "default-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'; object-src 'none'",
});

function withSecurityHeaders(response) {
    const headers = new Headers(response.headers);
    for (const [name, value] of Object.entries(SECURITY_HEADERS))
        if (!headers.has(name)) headers.set(name, value);
    return new Response(response.body, { status: response.status, statusText: response.statusText, headers });
}

// Admin routes only accept a session token ("zs_..."). The real password / a team code is accepted ONLY by
// POST /admin/session (login). Set ALLOW_RAW_AUTH=1 on the Worker to bring the old behaviour back.
const rawCredential = (auth) => /^Bearer\s+\S/i.test(auth) && !/^Bearer\s+zs_/i.test(auth);

async function handle(request, env, ctx) {
    const url = new URL(request.url), path = url.pathname.replace(/\/+$/, '') || '/', m = request.method;
    const e2 = chain(env, ctx);
    const auth = request.headers.get('Authorization') || '';

    if (path === '/health' && m === 'GET') {
        const h = await healthReport(env);
        return json(h, h.ok ? 200 : 503);
    }

    // which build is live (the number comes from tools/build.py --bump)
    if (path === '/version' && m === 'GET')
        return json({ worker: 'zestest', version: VERSION });

    // login probe: GET /admin/verify goes through the real layers, so wrong passwords are counted and rejected there
    const probe = (cred) => botPart.fetch(new Request(new URL('/admin/verify', request.url), { headers: { Authorization: 'Bearer ' + cred, 'CF-Connecting-IP': request.headers.get('CF-Connecting-IP') || 'x' } }), e2, ctx);
    const special = await authRoutes(request, env, path, m, probe);
    if (special)
        return special;

    let req = request, renew = null;
    const sm = /^Bearer\s+(zs_\S+)$/i.exec(auth);
    if (sm) {
        const cred = env.ADMIN_PASSWORD ? await openSession(env, sm[1]) : null;
        if (!cred)
            return json({ error: 'unauthorized' }, 401);
        const headers = new Headers(request.headers);
        headers.set('Authorization', 'Bearer ' + cred);
        req = new Request(request, { headers });
        renew = cred;
        // REQUIRE_2FA=1: the owner can sign in, but nothing in the panel works until 2FA is switched on (only /admin/2fa/*)
        if (env.REQUIRE_2FA && isOwnerCred(env, cred) && path.startsWith('/admin/') && !path.startsWith('/admin/2fa') && !(await twofaEnabled(env)))
            return json({ error: '2fa_setup_required' }, 403);
    }
    else if (path.startsWith('/admin/') && m !== 'OPTIONS' && rawCredential(auth) && !env.ALLOW_RAW_AUTH)
        return json({ error: 'unauthorized' }, 401);

    // Infrastructure inventory is owner-only and read-only. Never expose secret values or provider credentials.
    if (path === '/admin/integrations' && m === 'GET') {
        if (!renew) return json({ error: 'unauthorized' }, 401);
        if (!isOwnerCred(env, renew)) return json({ error: 'forbidden' }, 403);
        return json(await integrationHealth(env));
    }

    // manual purge of the public cache (/roms /latest /site): any signed-in admin; also logged by the admin audit
    if (path === '/admin/cache/purge' && m === 'POST') {
        if (!renew)
            return json({ error: 'unauthorized' }, 401);
        cacheClear(url, ctx);
        return json({ ok: true });
    }

    // public GET endpoints: short cache
    const cacheable = m === 'GET' && !renew && PUBLIC_PATHS.includes(path) && !(path === '/latest' && (url.searchParams.has('device') || url.searchParams.has('sub'))); // per-phone /latest is not shared
    if (cacheable) {
        const hit = await cacheGet(url, path);
        if (hit)
            return withEtag(request, hit);
    }
    if (m !== 'GET' && m !== 'OPTIONS' && path.startsWith('/admin/'))
        cacheClear(url, ctx); // an admin change shows up at once

    const res = await botPart.fetch(req, e2, ctx);
    if (cacheable && res.status === 200)
        return withEtag(request, await cachePut(url, path, res, ctx));
    return res;
}

export default {
    async fetch(request, env, ctx) {
        const incoming = new URL(request.url);
        // Reject ambiguous authority headers before routing (including the WebSocket upgrade path).
        const host = request.headers.get('Host');
        if (host && host.toLowerCase() !== incoming.host.toLowerCase())
            return withSecurityHeaders(withCors(json({ error: 'invalid host' }, 421), request, env));
        if (incoming.pathname === '/ws')
            return chatPart.worker.fetch(request, env);
        // one id per request: sent back in X-Request-Id and written in the logs, so a user report can be matched to a log line
        const rid = crypto.randomUUID().slice(0, 8), t0 = Date.now();
        const u = new URL(request.url);
        let res;
        try {
            const g = await guardRequest(request, incoming.pathname === '/admin/site' ? 1300 * 1024 : undefined);
            res = g instanceof Response ? withCors(g, request, env) : withCors(await handle(g, env, ctx), g, env);
        }
        catch (e) {
            console.error(JSON.stringify({ rid, err: 'request_failed', path: u.pathname }));
            // one error shape everywhere: { error, request_id }
            res = withCors(json({ error: 'internal error', request_id: rid }, 500), request, env);
        }
        // admin action log (successful changes only; see admin-audit.js)
        if (isAuditable(request.method, u.pathname.replace(/\/+$/, ''), res.status))
            ctx.waitUntil(auditAdmin(env, request, u.pathname.replace(/\/+$/, ''), res.status));
        res = await withRetryAfter(res);
        res = new Response(res.body, res);
        res.headers.set('X-Request-Id', rid);
        res.headers.append('Access-Control-Expose-Headers', 'X-Request-Id');
        if (request.method !== 'GET' || res.status >= 400)
            console.log(JSON.stringify({ rid, m: request.method, path: u.pathname, status: res.status, ms: Date.now() - t0 }));
        return withSecurityHeaders(res);
    },
    async scheduled(event, env, ctx) {
        // daily KV -> R2 backup (only if an R2 binding named BACKUP exists; see wrangler.jsonc)
        ctx.waitUntil(backupToR2(env)
            .then((r) => recordBackup(env, r))
            .catch(() => { console.error('backup failed: backup_operation_error'); return recordBackup(env, { error: true }); }));
        ctx.waitUntil(checkConfig(env).catch(() => { }));
        try {
            const r = await botPart.scheduled(event, chain(env, ctx), ctx);
            ctx.waitUntil(recordCron(env, true));
            return r;
        }
        catch (e) {
            console.error('scheduled failed: scheduled_operation_error');
            ctx.waitUntil(tgAlert(env, 'cron', '⚠️ مهمة الـ cron الساعية فشلت. شوف Workers Logs في Cloudflare.'));
            throw e;
        }
    },
};
