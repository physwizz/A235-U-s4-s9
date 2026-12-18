// ======================================================================
// 1) CORE (old zestest): releases, suggestions, web push
// ======================================================================
import { rlHit, rlPeek, rlReset, rlIncr, rlGet, rlClaim } from '../limiter.js';
import { REF_BUCKETS, normRef, refKey, monthOf } from '../refs.js';
import { cleanText } from '../guard.js';
import { LIMITS } from '../limits.js';
import { turnstileOk } from '../turnstile.js';
import { vapid, sendPush, subKey, pushHostOk } from './push.js';
import { releaseModels, normDevice, fitsDevice, releaseChannel } from '../devices.js';
export const corePart = (() => {
// Project Zest Worker — releases, suggestions, web-push alerts.
// Bindings needed: KV namespace "ZEST", secrets "ADMIN_PASSWORD" and "VAPID_SUBJECT" (mailto:you@gmail.com)
// Optional: secret "TG_TOKEN" (Telegram bot token) to get suggestions in Telegram
const CORS = {
    'Access-Control-Allow-Methods': 'GET,POST,PUT,DELETE,OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Reauth, Idempotency-Key',
    'Access-Control-Max-Age': '86400',
};
const json = (data, status = 200, extra = {}) => new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...CORS, ...extra },
});
const err = (msg, status = 400, extra) => json({ error: msg }, status, extra);
const enc = new TextEncoder();
const b64u = (buf) => {
    let s = '';
    for (const b of new Uint8Array(buf))
        s += String.fromCharCode(b);
    return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};
const rid = () => Date.now().toString(36) + [...crypto.getRandomValues(new Uint8Array(3))].map((b) => b.toString(36).padStart(2, '0')).join('').slice(0, 4);
function safeEqual(a, b) {
    const x = enc.encode(String(a)), y = enc.encode(String(b));
    let d = x.length ^ y.length;
    for (let i = 0; i < Math.max(x.length, y.length); i++)
        d |= (x[i] || 0) ^ (y[i] || 0);
    return d === 0;
}
function httpsUrl(u) {
    try {
        const p = new URL(String(u || '').trim());
        return p.protocol === 'https:' ? p.href : null;
    }
    catch (e) {
        return null;
    }
}
async function listAll(kv, prefix) {
    const keys = [];
    let cursor;
    do {
        const r = await kv.list({ prefix, cursor, limit: 1000 });
        keys.push(...r.keys);
        cursor = r.list_complete ? null : r.cursor;
    } while (cursor);
    return keys;
}
// ---------- Telegram ----------
const tgApi = (env, method, payload) => fetch(`https://api.telegram.org/bot${env.TG_TOKEN}/${method}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
}).then((r) => r.json()).catch(() => ({ ok: false }));
async function tgSecret(env) {
    const h = await crypto.subtle.digest('SHA-256', enc.encode('zest-hook:' + env.TG_TOKEN));
    return b64u(h).slice(0, 40);
}
async function tgSend(env, text) {
    if (!env.TG_TOKEN)
        return false;
    const chat = await env.ZEST.get('tg:chat');
    if (!chat)
        return false;
    const r = await tgApi(env, 'sendMessage', { chat_id: chat, text: text.slice(0, 4000) });
    return !!r.ok;
}
// ---------- releases ----------
async function allReleases(env) {
    const keys = await listAll(env.ZEST, 'rel:');
    const items = await Promise.all(keys.map(async (k) => {
        const r = await env.ZEST.get(k.name, 'json');
        if (r) {
            const c = parseInt((await env.ZEST.get('dlcnt:' + r.id)) || '0', 10);
            if (c)
                r.dl = (r.dl || 0) + c; // old count kept inside the record + new separate counter
        }
        return r;
    }));
    return items.filter(Boolean).sort((a, b) => (b.date || 0) - (a.date || 0));
}
// the newest release without reading every record: ids start with a base-36 timestamp, so the biggest key is the newest
async function newestRelease(env) {
    const keys = await listAll(env.ZEST, 'rel:');
    if (!keys.length)
        return null;
    return env.ZEST.get(keys.map((k) => k.name).sort().pop(), 'json');
}
// file name for the updater list: the last part of the download link, or the release name
function fileName(r) {
    try {
        const f = decodeURIComponent(new URL(r.url).pathname.split('/').pop() || '');
        if (f)
            return f.slice(0, 200);
    }
    catch (e) { }
    return String(r.name || 'zest').replace(/[^\w.-]+/g, '-').slice(0, 80) + '.zip';
}
const RELEASE_FIELDS = new Set(['name', 'info', 'url', 'changelog', 'sha256', 'size', 'notes', 'bugs', 'downloads', 'credit', 'support', 'owner']);
// optional text blocks of the Telegram post: left out of the body = default text, '' = empty
const POST_FIELDS = { owner: 200, notes: 1000, bugs: 1000, downloads: 600, credit: 400, support: 800 };
function cleanRelease(b) {
    if (!b || typeof b !== 'object' || Array.isArray(b)) return { error: 'body must be an object' };
    if (Object.keys(b).some((k) => !RELEASE_FIELDS.has(k))) return { error: 'unknown release field' };
    for (const k of ['name', 'url']) if (typeof b[k] !== 'string') return { error: k + ' must be a string' };
    for (const k of ['info', 'changelog', 'sha256', ...Object.keys(POST_FIELDS)]) if (b[k] !== undefined && typeof b[k] !== 'string') return { error: k + ' must be a string' };
    for (const [k, n] of Object.entries(POST_FIELDS)) if ((b[k] || '').length > n) return { error: k + ' too long (max ' + n + ' characters)' };
    if (b.size !== undefined && (typeof b.size !== 'number' || !Number.isFinite(b.size) || b.size < 0 || b.size > 20e9)) return { error: 'bad size' };
    const name = b.name.trim();
    if (!name || name.length > 80) return { error: 'name required (max 80 characters)' };
    const url = httpsUrl(b.url);
    if (!url || url.length > 2048) return { error: 'url must be a valid https URL (max 2048 characters)' };
    const sum = (b.sha256 || '').trim().toLowerCase();
    if (sum && !/^[a-f0-9]{64}$/.test(sum)) return { error: 'bad sha256' };
    if ((b.info || '').length > 160) return { error: 'info too long' };
    if ((b.changelog || '').length > 4000) return { error: 'changelog too long' };
    const out = { name, info: (b.info || '').trim(), url, changelog: b.changelog || '', sha256: sum, size: b.size || 0 };
    for (const k of Object.keys(POST_FIELDS)) if (b[k] !== undefined) out[k] = b[k].trim();
    return out;
}
// ---------- community projects (shown in the app / site menu, managed from the admin panel) ----------
const PROJECT_FIELDS = new Set(['title', 'description', 'url', 'image', 'author', 'tag']);
async function allProjects(env) {
    const keys = await listAll(env.ZEST, 'proj:');
    const items = await Promise.all(keys.map((k) => env.ZEST.get(k.name, 'json')));
    return items.filter(Boolean).sort((a, b) => (b.date || 0) - (a.date || 0));
}
function cleanProject(b) {
    if (!b || typeof b !== 'object' || Array.isArray(b)) return { error: 'body must be an object' };
    if (Object.keys(b).some((k) => !PROJECT_FIELDS.has(k))) return { error: 'unknown project field' };
    for (const k of ['title', 'url']) if (typeof b[k] !== 'string') return { error: k + ' must be a string' };
    for (const k of ['description', 'image', 'author', 'tag']) if (b[k] !== undefined && typeof b[k] !== 'string') return { error: k + ' must be a string' };
    const title = b.title.trim();
    if (!title || title.length > 80) return { error: 'title required (max 80 characters)' };
    const url = httpsUrl(b.url);
    if (!url || url.length > 2048) return { error: 'url must be a valid https URL (max 2048 characters)' };
    let image = '';
    if ((b.image || '').trim()) {
        image = httpsUrl(b.image);
        if (!image || image.length > 2048) return { error: 'image must be a valid https URL (max 2048 characters)' };
    }
    const description = (b.description || '').trim(), author = (b.author || '').trim(), tag = (b.tag || '').trim();
    if (description.length > 600) return { error: 'description too long (max 600 characters)' };
    if (author.length > 60) return { error: 'author too long (max 60 characters)' };
    if (tag.length > 30) return { error: 'tag too long (max 30 characters)' };
    return { title, description, url, image, author, tag };
}
async function digestText(value) {
    const h = await crypto.subtle.digest('SHA-256', enc.encode(String(value)));
    return b64u(h);
}
function pageArgs(url, max = 100, fallback = 25) {
    const raw = url.searchParams.get('limit');
    const limit = raw === null ? fallback : Number(raw);
    if (!Number.isInteger(limit) || limit < 1 || limit > max) return { error: 'limit must be between 1 and ' + max };
    const offsetRaw = url.searchParams.get('offset') || '0';
    if (!/^\d{1,9}$/.test(offsetRaw)) return { error: 'bad offset' };
    return { limit, offset: Number(offsetRaw) };
}
// ---------- admin auth (with brute-force limit) ----------
async function isAdmin(request, env) {
    const ip = request.headers.get('CF-Connecting-IP') || 'x';
    const rl = 'rl:' + ip;
    const fails = await rlPeek(env, rl);
    if (fails >= 10)
        return 429;
    const tok = (request.headers.get('Authorization') || '').replace(/^Bearer\s+/i, '');
    if (env.ADMIN_PASSWORD && tok && safeEqual(tok, env.ADMIN_PASSWORD)) {
        if (fails)
            await rlReset(env, rl); // a correct password clears the counter
        return 200;
    }
    await rlHit(env, rl, 900);
    return 401;
}
async function body(request) {
    try {
        return (await request.json()) || {};
    }
    catch (e) {
        return {};
    }
}
return {
    async fetch(request, env, ctx) {
        if (request.method === 'OPTIONS')
            return new Response(null, { status: 204, headers: CORS });
        const url = new URL(request.url);
        const path = url.pathname.replace(/\/+$/, '') || '/';
        const m = request.method;
        try {
            // ----- public -----
            if (path === '/' && m === 'GET')
                return json({ ok: true, service: 'zest' });
            if (path === '/' && m === 'POST') {
                const b = await body(request);
                if (b.website)
                    return json({ ok: true }); // honeypot
                const text = cleanText(b.text).slice(0, 1000);
                if (text.length < 3)
                    return err('text required');
                const ip = request.headers.get('CF-Connecting-IP') || 'x';
                if (env.PUB_LIMITER && !(await env.PUB_LIMITER.limit({ key: 'sug:' + ip })).success)
                    return err('slow down', 429);
                // optional Turnstile (only when TURNSTILE_SECRET is set)
                if (!(await turnstileOk(env, b['cf-turnstile-response'], ip)))
                    return err('captcha failed', 400);
                // one suggestion per IP per minute
                if (!(await rlHit(env, 'rls:' + ip, 60, 1)).ok)
                    return err('slow down', 429);
                // a daily ceiling per IP: a bot that waits a minute between posts cannot fill the inbox all day
                if (!(await rlHit(env, 'rld:' + ip, 86400, LIMITS.SUGGESTION_PER_IP_DAY)).ok)
                    return err('daily limit', 429, { 'Retry-After': '86400' });
                // global caps (spam can rotate IPs): 60 stored / hour, 10 Telegram messages / hour
                const hour = Math.floor(Date.now() / 3600000);
                if (!(await rlHit(env, 'rlg:' + hour, 3700, 60)).ok)
                    return err('busy', 429);
                const tn = (await rlHit(env, 'rlt:' + hour, 3700)).count - 1;
                const key = 'sug:' + String(9999999999999 - Date.now()).padStart(13, '0') + rid();
                const sname = cleanText(b.name).slice(0, 60);
                await env.ZEST.put(key, JSON.stringify({ name: sname, text, date: Date.now() }));
                const msg = tn < 10
                    ? `💡 اقتراح جديد على Project Zest\nمن: ${sname || 'بدون اسم'}\n\n${text}`
                    : tn === 10 ? '⚠️ اقتراحات كتير في ساعة واحدة. باقي الرسائل هتلاقيها في لوحة الأدمن بس.' : null;
                const note = (msg ? tgSend(env, msg) : Promise.resolve()).catch(() => { });
                if (ctx && ctx.waitUntil)
                    ctx.waitUntil(note);
                else
                    await note;
                return json({ ok: true });
            }
            if (path === '/projects' && m === 'GET') {
                const list = await allProjects(env);
                return json(list.map((p) => ({ id: p.id, title: p.title, description: p.description || '', url: p.url, image: p.image || '', author: p.author || '', tag: p.tag || '', date: p.date || 0 })));
            }
            if (path === '/roms' && m === 'GET') {
                const list = await allReleases(env);
                return json(list.map((r) => ({
                    id: r.id, name: r.name, info: r.info, changelog: r.changelog, date: r.date, dl: r.dl || 0, sha256: r.sha256 || '', size: r.size || 0, file: fileName(r),
                    ...Object.fromEntries(['owner', 'notes', 'bugs', 'downloads', 'credit', 'support'].filter((k) => typeof r[k] === 'string').map((k) => [k, r[k]])),
                    url: `${url.origin}/dl/${r.id}`, // counted redirect
                })));
            }
            if (path.startsWith('/dl/') && m === 'GET') {
                const id = path.slice(4);
                const r = await env.ZEST.get('rel:' + id, 'json');
                if (!r)
                    return err('not found', 404);
                // count once per IP per release every 10 minutes; the redirect always works, even if KV refuses a write
                try {
                    const ip = request.headers.get('CF-Connecting-IP') || 'x';
                    // cheap in-memory limiter first, so a flood never reaches KV (KV writes are limited per day)
                    const pass = env.PUB_LIMITER ? (await env.PUB_LIMITER.limit({ key: 'dl:' + ip })).success : true;
                    if (pass && (await rlHit(env, 'dlc:' + id + ':' + ip, 600)).count === 1) {
                        // own key: never rewrites (or overwrites) the release record that the admin edits
                        const ck = 'dlcnt:' + id;
                        await env.ZEST.put(ck, String(await rlIncr(env, ck, parseInt((await env.ZEST.get(ck)) || '0', 10))));
                        // where the link came from (?ref=telegram...): one counter per month and source, kept in the Durable Object (no KV write)
                        const rk = refKey(monthOf(), normRef(url.searchParams.get('ref')));
                        if (env.RL)
                            await rlIncr(env, rk, 0);
                        else
                            await env.ZEST.put(rk, String((parseInt((await env.ZEST.get(rk)) || '0', 10) || 0) + 1));
                    }
                }
                catch (e) { }
                return new Response(null, { status: 302, headers: { Location: r.url, ...CORS } });
            }
            if (path === '/latest' && m === 'GET') {
                // ?device=A235F, or ?sub=<hash of the push endpoint> (the service worker): the newest build for that phone
                let dev = normDevice(url.searchParams.get('device'));
                const sh = url.searchParams.get('sub') || '';
                if (!dev && /^[\w-]{20,60}$/.test(sh)) {
                    const sub = await env.ZEST.get('sub:' + sh, 'json');
                    dev = (sub && sub.device) || '';
                }
                const r = (await allReleases(env)).find((x) => fitsDevice(x, dev));
                return json(r ? { name: r.name, info: r.info } : {});
            }
            // update list for an in-ROM updater app, in the LineageOS updater format: GET /ota/A235F (or /ota/A235F.json)
            const om = path.match(/^\/ota\/([\w-]{3,12}?)(?:\.json)?$/);
            if (om && m === 'GET') {
                const dev = normDevice(om[1]);
                if (!dev)
                    return err('bad device');
                const ip = request.headers.get('CF-Connecting-IP') || 'x';
                if (env.PUB_LIMITER && !(await env.PUB_LIMITER.limit({ key: 'ota:' + ip })).success)
                    return err('slow down', 429);
                // ?channel=beta also lists test builds (named alpha/beta/rc/test/canary); the default is stable builds only
                const beta = url.searchParams.get('channel') === 'beta';
                const list = (await allReleases(env)).filter((r) => fitsDevice(r, dev) && (beta || releaseChannel(r) === 'stable'));
                return json({
                    response: list.map((r) => ({
                        datetime: Math.floor((r.date || 0) / 1000), filename: fileName(r), id: r.sha256 || r.id, romtype: releaseChannel(r),
                        size: r.size || 0, url: `${url.origin}/dl/${r.id}`, version: r.name, ...(r.sha256 ? { sha256: r.sha256 } : {}),
                    })),
                }, 200, { 'Cache-Control': 'public, max-age=0, s-maxage=60' });
            }
            if (path === '/tg/hook' && m === 'POST') {
                if (!env.TG_TOKEN || request.headers.get('X-Telegram-Bot-Api-Secret-Token') !== (await tgSecret(env)))
                    return err('forbidden', 403);
                const u = await body(request);
                const msg = u.message || {};
                const chatId = msg.chat && msg.chat.id;
                if (chatId && String(msg.text || '').startsWith('/start')) {
                    if (await env.ZEST.get('tg:open')) {
                        await env.ZEST.put('tg:chat', String(chatId));
                        await env.ZEST.delete('tg:open');
                        await tgApi(env, 'sendMessage', { chat_id: chatId, text: '✅ تم الربط. هتوصلك هنا اقتراحات زوار موقع Project Zest.' });
                    }
                    else {
                        await tgApi(env, 'sendMessage', { chat_id: chatId, text: 'هذا البوت خاص.' });
                    }
                }
                return json({ ok: true });
            }
            if (path === '/push/key' && m === 'GET')
                return json({ key: (await vapid(env)).pub });
            if (path === '/push/sub' && m === 'POST') {
                const s = await body(request);
                const k = s.keys && typeof s.keys === 'object' ? s.keys : null;
                if (!httpsUrl(s.endpoint) || String(s.endpoint).length > 1000 || !k)
                    return err('bad subscription');
                if (!pushHostOk(s.endpoint))
                    return err('bad subscription');
                if (typeof k.p256dh !== 'string' || typeof k.auth !== 'string' || k.p256dh.length > 200 || k.auth.length > 100)
                    return err('bad subscription');
                // limits: 5 new subscriptions / hour per IP, 200 / hour overall (checked before any write)
                const ip = request.headers.get('CF-Connecting-IP') || 'x';
                if (env.PUB_LIMITER && !(await env.PUB_LIMITER.limit({ key: 'sub:' + ip })).success)
                    return err('slow down', 429);
                const hr = Math.floor(Date.now() / 3600000);
                const skey = await subKey(s.endpoint);
                const old = await env.ZEST.get(skey, 'json');
                if (!old) {
                    if (!(await rlHit(env, 'rlp:' + hr + ':' + ip, 3700, 5)).ok || !(await rlHit(env, 'rlpg:' + hr, 3700, 200)).ok)
                        return err('slow down', 429);
                }
                // language (for the notification text) and topics ("rel" = new versions, "news" = announcements)
                const lang = /^[a-z]{2,3}$/.test(String(s.lang || '')) ? s.lang : (old && old.lang) || 'en';
                const topics = Array.isArray(s.topics) ? s.topics.filter((t) => t === 'rel' || t === 'news') : (old && old.topics) || ['rel', 'news'];
                // phone model ("A235F") so alerts for other phones are skipped; '' = every build. Not sent = keep the old one
                const device = s.device === undefined ? (old && old.device) || '' : normDevice(s.device);
                await env.ZEST.put(skey, JSON.stringify({ endpoint: s.endpoint, keys: { p256dh: k.p256dh, auth: k.auth }, date: old ? old.date : Date.now(), lang, topics, device }));
                return json({ ok: true });
            }
            if (path === '/push/unsub' && m === 'POST') {
                const s = await body(request);
                if (s.endpoint)
                    await env.ZEST.delete(await subKey(String(s.endpoint)));
                return json({ ok: true });
            }
            // ----- admin -----
            if (path.startsWith('/admin/')) {
                const a = await isAdmin(request, env);
                if (a !== 200)
                    return err(a === 429 ? 'too many attempts' : 'unauthorized', a);
                // cheap "is this credential valid?" check used by the login (team members are allowed too)
                if (path === '/admin/verify' && m === 'GET')
                    return json({ ok: true });
                if (path === '/admin/releases' && m === 'GET') {
                    const [all, subs] = await Promise.all([allReleases(env), listAll(env.ZEST, 'sub:')]);
                    const meta = { subs: subs.length, tg: !!(await env.ZEST.get('tg:chat')) };
                    // Backwards-compatible pagination: legacy clients still receive the full list.
                    if (url.searchParams.has('limit') || url.searchParams.has('offset')) {
                        const pg = pageArgs(url, 100, 25);
                        if (pg.error) return err(pg.error);
                        const releases = all.slice(pg.offset, pg.offset + pg.limit);
                        const next = pg.offset + releases.length < all.length ? String(pg.offset + releases.length) : null;
                        return json({ releases, ...meta, total: all.length, next_offset: next });
                    }
                    return json({ releases: all, ...meta });
                }
                if (path === '/admin/releases' && m === 'POST') {
                    const c = cleanRelease(await body(request));
                    if (c.error) return err(c.error);
                    // Optional idempotency key: the Durable Object claim prevents concurrent duplicate creates.
                    // A retry with the same key/body returns the original response for 24 hours.
                    const idem = request.headers.get('Idempotency-Key') || '';
                    if (idem) {
                        if (!/^[A-Za-z0-9._~-]{16,128}$/.test(idem)) return err('invalid idempotency key');
                        const ik = 'idem:release:' + await digestText(idem);
                        const fp = await digestText(JSON.stringify(c));
                        const cached = await env.ZEST.get(ik, 'json');
                        if (cached) return cached.fp === fp ? json(cached.response, 200, { 'Idempotency-Replayed': 'true' }) : err('idempotency key reused with a different payload', 409);
                        const claim = await rlClaim(env, 'idem-release:' + await digestText(idem), 1, 86400);
                        if (!claim.ok) {
                            const retry = await env.ZEST.get(ik, 'json');
                            return retry && retry.fp === fp ? json(retry.response, 200, { 'Idempotency-Replayed': 'true' }) : err('request with this idempotency key is already processing or was previously used', 409);
                        }
                        const r = { id: rid(), ...c, date: Date.now(), dl: 0 };
                        await env.ZEST.put('rel:' + r.id, JSON.stringify(r));
                        await env.ZEST.put(ik, JSON.stringify({ fp, response: r }), { expirationTtl: 86400 });
                        return json(r, 200);
                    }
                    const r = { id: rid(), ...c, date: Date.now(), dl: 0 };
                    await env.ZEST.put('rel:' + r.id, JSON.stringify(r));
                    return json(r, 200);
                }
                const rm = path.match(/^\/admin\/releases\/([\w-]+)$/);
                if (rm && m === 'PUT') {
                    const old = await env.ZEST.get('rel:' + rm[1], 'json');
                    if (!old)
                        return err('not found', 404);
                    const c = cleanRelease(await body(request));
                    if (c.error)
                        return err(c.error);
                    const r = { ...old, ...c };
                    await env.ZEST.put('rel:' + rm[1], JSON.stringify(r));
                    return json(r);
                }
                if (rm && m === 'DELETE') {
                    await env.ZEST.delete('rel:' + rm[1]);
                    return json({ ok: true });
                }
                // community projects: list / add / edit / delete
                if (path === '/admin/projects' && m === 'GET')
                    return json({ projects: await allProjects(env) });
                if (path === '/admin/projects' && m === 'POST') {
                    const c = cleanProject(await body(request));
                    if (c.error) return err(c.error);
                    if ((await listAll(env.ZEST, 'proj:')).length >= 200) return err('too many projects (max 200)');
                    const p = { id: rid(), ...c, date: Date.now() };
                    await env.ZEST.put('proj:' + p.id, JSON.stringify(p));
                    return json(p, 200);
                }
                const pm = path.match(/^\/admin\/projects\/([\w-]+)$/);
                if (pm && m === 'PUT') {
                    const old = await env.ZEST.get('proj:' + pm[1], 'json');
                    if (!old) return err('not found', 404);
                    const c = cleanProject(await body(request));
                    if (c.error) return err(c.error);
                    const p = { ...old, ...c };
                    await env.ZEST.put('proj:' + pm[1], JSON.stringify(p));
                    return json(p);
                }
                if (pm && m === 'DELETE') {
                    await env.ZEST.delete('proj:' + pm[1]);
                    return json({ ok: true });
                }
                // downloads by source (?ref=) for the last N months (default 3, max 12)
                if (path === '/admin/dl-refs' && m === 'GET') {
                    const n = Math.min(12, Math.max(1, parseInt(url.searchParams.get('months') || '3', 10) || 3));
                    const d = new Date();
                    const months = Array.from({ length: n }, (_, i) => monthOf(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() - i, 1)));
                    const counts = {}, totals = Object.fromEntries(REF_BUCKETS.map((r) => [r, 0]));
                    await Promise.all(months.map(async (mo) => {
                        counts[mo] = {};
                        await Promise.all(REF_BUCKETS.map(async (r) => {
                            const c = await rlGet(env, refKey(mo, r));
                            counts[mo][r] = c;
                            totals[r] += c;
                        }));
                    }));
                    return json({ months, counts, totals });
                }
                if (path === '/admin/suggestions' && m === 'GET') {
                    if (url.searchParams.has('cursor') || url.searchParams.has('limit')) {
                        const rawLimit = url.searchParams.get('limit') || '25';
                        const limit = Number(rawLimit), cursor = url.searchParams.get('cursor') || undefined;
                        if (!Number.isInteger(limit) || limit < 1 || limit > 100 || (cursor && cursor.length > 1024)) return err('bad pagination parameters');
                        const page = await env.ZEST.list({ prefix: 'sug:', limit, cursor });
                        const items = await Promise.all(page.keys.map(async (k) => ({ key: k.name, ...(await env.ZEST.get(k.name, 'json')) })));
                        return json({ items, next_cursor: page.list_complete ? null : page.cursor });
                    }
                    const keys = await listAll(env.ZEST, 'sug:');
                    const items = await Promise.all(keys.map(async (k) => ({ key: k.name, ...(await env.ZEST.get(k.name, 'json')) })));
                    return json(items);
                }
                if (path.startsWith('/admin/suggestions/') && m === 'DELETE') {
                    let key = '';
                    try { key = decodeURIComponent(path.slice('/admin/suggestions/'.length)); } catch (_) { return err('bad suggestion key'); }
                    if (!/^sug:\d{13}[A-Za-z0-9_-]{4,40}$/.test(key)) return err('bad suggestion key');
                    await env.ZEST.delete(key);
                    return json({ ok: true });
                }
                if (path === '/admin/tg/setup' && m === 'POST') {
                    if (!env.TG_TOKEN)
                        return err('TG_TOKEN missing');
                    const me = await tgApi(env, 'getMe', {});
                    if (!me.ok)
                        return err('bad bot token');
                    const w = await tgApi(env, 'setWebhook', { url: `${url.origin}/tg/hook`, secret_token: await tgSecret(env), allowed_updates: ['message'] });
                    if (!w.ok)
                        return err('webhook failed');
                    await env.ZEST.put('tg:open', '1', { expirationTtl: 600 });
                    return json({ ok: true, bot: me.result.username });
                }
                if (path === '/admin/tg/test' && m === 'POST') {
                    return json({ ok: await tgSend(env, '🔔 رسالة اختبار من Project Zest') });
                }
                if (path === '/admin/notify' && m === 'POST') {
                    const b = await request.json().catch(() => null);
                    if (!b || typeof b !== 'object' || Array.isArray(b) || Object.keys(b).some((k) => !['cursor', 'topic', 'release', 'device'].includes(k)) || (b.topic !== undefined && !['news', 'rel'].includes(b.topic)) || (b.cursor !== undefined && b.cursor !== null && (typeof b.cursor !== 'string' || b.cursor.length > 1024)) || (b.release !== undefined && typeof b.release !== 'string') || (b.device !== undefined && typeof b.device !== 'string')) return err('invalid notification payload');
                    const topic = b.topic === 'news' ? 'news' : 'rel';
                    // new-version alerts only go to people whose phone the build is for (a build that names no model goes to all).
                    // Which build: body.release (an id), else the newest one; body.device forces a model.
                    let models = [];
                    if (topic === 'rel') {
                        const forced = normDevice(b.device);
                        if (forced)
                            models = [forced];
                        else {
                            const rid2 = /^[\w-]{1,40}$/.test(String(b.release || '')) ? b.release : '';
                            const rel = rid2 ? await env.ZEST.get('rel:' + rid2, 'json') : await newestRelease(env);
                            if (rel)
                                models = releaseModels(rel);
                        }
                    }
                    const page = await env.ZEST.list({ prefix: 'sub:', cursor: b.cursor || undefined, limit: 20 });
                    let sent = 0, gone = 0, failed = 0, skipped = 0;
                    await Promise.all(page.keys.map(async (k) => {
                        const sub = await env.ZEST.get(k.name, 'json');
                        if (!sub)
                            return;
                        if (Array.isArray(sub.topics) && !sub.topics.includes(topic))
                            return; // this person turned this kind of alert off
                        if (models.length && sub.device && !models.includes(sub.device)) {
                            skipped++; // a build for another phone
                            return;
                        }
                        try {
                            const st = await sendPush(env, sub);
                            if (st === 404 || st === 410) {
                                await env.ZEST.delete(k.name);
                                gone++;
                            }
                            else if (st >= 200 && st < 300)
                                sent++;
                            else
                                failed++; // still 429 / 5xx after the retries: the subscription is kept
                        }
                        catch (e) {
                            failed++; /* network hiccup: keep the subscription */
                        }
                    }));
                    return json({ sent, gone, failed, skipped, cursor: page.list_complete ? null : page.cursor });
                }
            }
            return err('not found', 404);
        }
        catch (e) {
            return err('server error', 500);
        }
    },
};
})();
