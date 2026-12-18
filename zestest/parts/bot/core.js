// Worker helpers + `core` (admin API used by the bot)
import { autoAnnounce } from './releases.js';
import { cfg, toHtml } from './core-shared.js';
import { rememberOrigin, sleep } from './stats-shared.js';

// ===== worker =====
// worker3 -> worker2 (NEXT) -> zestest. Bindings: KV "ZEST", service "NEXT" = worker2, secrets "TG_TOKEN" and "ADMIN_PASSWORD"
// optional: "TG_OWNER" (your Telegram id) and "SITE_URL" (for the channel post image). The bot itself is in bot.js
const CORS = { 'Access-Control-Allow-Methods': 'GET,POST,PUT,DELETE,OPTIONS', 'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Reauth, Idempotency-Key' };
export const json = (d, status = 200) => new Response(JSON.stringify(d), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...CORS } });
export const log = (env, action) => env.ZEST.put('log:' + (1e13 - Date.now()) + Math.random().toString(36).slice(2, 6), JSON.stringify({ t: Date.now(), action }), { expirationTtl: 90 * 86400 });
const sha = async (s) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))].map(x => x.toString(16).padStart(2, '0')).join('');
export const xml = s => String(s || '').replace(/[\x00-\x08\x0b\x0c\x0e-\x1f]/g, '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
async function rss(env, url) {
    const r = await env.NEXT.fetch(new Request(new URL('/roms', url)));
    if (!r.ok)
        return new Response('error', { status: 502 });
    const items = (await r.json()).map(v => `<item><title>${xml(v.name)}</title><link>${xml(v.url)}</link><guid isPermaLink="false">${xml(v.id)}</guid><pubDate>${new Date(v.date).toUTCString()}</pubDate><description>${xml([v.info, v.changelog].filter(Boolean).join('\n'))}</description></item>`).join('');
    return new Response(`<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>Project Zest</title><link>${url.origin}/roms</link><description>ROM releases</description>${items}</channel></rss>`, { headers: { 'Content-Type': 'application/rss+xml; charset=utf-8', ...CORS } });
}
// Explicit RBAC policy. Legacy team records without a role remain editors for compatibility.
const ROLE_PERMISSIONS = {
    viewer: new Set(['GET /admin/verify', 'GET /admin/releases', 'GET /admin/suggestions']),
    editor: new Set(['GET /admin/verify', 'GET /admin/releases', 'GET /admin/suggestions', 'POST /admin/releases', 'POST /admin/notify']),
};
const memberAllowed = (member, method, path) => {
    const role = member && member.role || 'editor';
    const rules = ROLE_PERMISSIONS[role];
    if (!rules) return false;
    if (rules.has(method + ' ' + path)) return true;
    return role === 'editor' && method === 'PUT' && /^\/admin\/releases\/[\w-]+$/.test(path);
};
const isObject = (v) => !!v && typeof v === 'object' && !Array.isArray(v);
const onlyKeys = (v, keys) => Object.keys(v).every((k) => keys.includes(k));
export const core = {
    async fetch(request, env, ctx) {
        const url = new URL(request.url), path = url.pathname.replace(/\/+$/, '') || '/', m = request.method;
        if (m === 'OPTIONS')
            return new Response(null, { status: 204, headers: CORS });
        if (path === '/site' && m === 'GET') {
            const c = await cfg(env);
            const bg = c.bg === 'upload' ? url.origin + '/site/bg?v=' + (c.bgv || 1) : (typeof c.bg === 'string' ? c.bg : '');
            return json({ banner: c.banner, maint: c.maint, bg, navBlur: typeof c.navBlur === 'number' ? c.navBlur : 6 });
        }
        // Uploaded site background image (stored in KV as a data URL, served as a normal cacheable image).
        if (path === '/site/bg' && m === 'GET') {
            const raw = await env.ZEST.get('site:bg');
            const hit = raw && /^data:(image\/(?:webp|jpeg|png));base64,([A-Za-z0-9+/=]+)$/.exec(raw);
            if (!hit)
                return new Response('not found', { status: 404, headers: CORS });
            const bin = atob(hit[2]), bytes = new Uint8Array(bin.length);
            for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
            return new Response(bytes, { headers: { ...CORS, 'Content-Type': hit[1], 'Cache-Control': 'public, max-age=31536000, immutable', 'X-Content-Type-Options': 'nosniff' } });
        }
        if (path === '/latest' && m === 'GET') {
            const t = await env.ZEST.get('push:msg');
            if (t)
                return json({ name: t });
        }
        if (path === '/rss' && m === 'GET')
            return rss(env, url);
        if (!path.startsWith('/admin/'))
            return env.NEXT.fetch(request);
        // per-IP rate limit on every admin route (binding ADMIN_LIMITER in wrangler.jsonc)
        if (env.ADMIN_LIMITER) {
            const { success } = await env.ADMIN_LIMITER.limit({ key: request.headers.get('CF-Connecting-IP') || 'x' });
            if (!success)
                return json({ error: 'slow down' }, 429);
        }
        const token = (request.headers.get('Authorization') || '').replace(/^Bearer\s+/i, '');
        const member = token.startsWith('zm_') ? await env.ZEST.get('team:' + await sha(token), 'json') : null;
        if (member) {
            if (!memberAllowed(member, m, path))
                return json({ error: 'forbidden' }, 403);
            if (!env.ADMIN_PASSWORD)
                return json({ error: 'ADMIN_PASSWORD missing' }, 500);
            const headers = new Headers(request.headers);
            headers.set('Authorization', 'Bearer ' + env.ADMIN_PASSWORD);
            request = new Request(request, { headers });
        }
        const who = member ? member.name + ': ' : '';
        if (!/^\/admin\/(site|announce|links|publish|log|team(\/[a-f0-9]{64})?)$/.test(path)) {
            const res = await env.NEXT.fetch(request);
            if (res.ok && m !== 'GET' && path !== '/admin/notify')
                ctx.waitUntil(log(env, who + m + ' ' + path.slice(7)));
            if (res.ok && m === 'POST' && path === '/admin/releases')
                ctx.waitUntil(rememberOrigin(env, url.origin).then(() => sleep(2500)).then(() => autoAnnounce(env, url.origin)).catch(() => { }));
            return res;
        }
        // new routes: zestest checks the password
        const check = await env.NEXT.fetch(new Request(new URL('/admin/releases', url), { headers: request.headers }));
        if (!check.ok)
            return check;
        const { releases } = await check.json();
        const b = m === 'GET' ? {} : await request.json().catch(() => null);
        if (m !== 'GET' && !isObject(b)) return json({ error: 'body must be a JSON object' }, 400);
        if (path === '/admin/site' && m === 'GET')
            return json(await cfg(env));
        if (path === '/admin/site' && m === 'PUT') {
            if (!onlyKeys(b, ['banner', 'maint', 'channel', 'bg', 'bgData', 'navBlur']) || (b.banner !== undefined && typeof b.banner !== 'string') || (b.maint !== undefined && typeof b.maint !== 'boolean') || (b.channel !== undefined && typeof b.channel !== 'string') || (b.bg !== undefined && typeof b.bg !== 'string') || (b.bgData !== undefined && typeof b.bgData !== 'string')) return json({ error: 'invalid site settings' }, 400);
            if (b.navBlur !== undefined && (typeof b.navBlur !== 'number' || !(b.navBlur >= 0 && b.navBlur <= 40))) return json({ error: 'navBlur must be a number from 0 to 40' }, 400);
            const old = await cfg(env);
            let bg = typeof old.bg === 'string' ? old.bg : '', bgv = old.bgv || 0;
            if (b.bg !== undefined) {
                const v = b.bg.trim();
                if (v === '') { bg = ''; }
                else if (v === 'upload') {
                    if (b.bgData !== undefined) {
                        if (b.bgData.length > 1200000 || !/^data:image\/(?:webp|jpeg|png);base64,[A-Za-z0-9+/=]+$/.test(b.bgData)) return json({ error: 'invalid background image' }, 400);
                        await env.ZEST.put('site:bg', b.bgData);
                        bgv = Date.now();
                    }
                    else if (old.bg !== 'upload') return json({ error: 'no uploaded background image' }, 400);
                    bg = 'upload';
                }
                else {
                    if (v.length > 2048 || !/^https:\/\//i.test(v)) return json({ error: 'background must be an https image URL' }, 400);
                    bg = v;
                }
            }
            await env.ZEST.put('site:cfg', JSON.stringify({ banner: (b.banner !== undefined ? b.banner : old.banner || '').slice(0, 300), maint: b.maint !== undefined ? b.maint === true : old.maint === true, channel: (b.channel !== undefined ? b.channel : old.channel || '').trim().slice(0, 60), bg, bgv, navBlur: b.navBlur !== undefined ? Math.round(b.navBlur) : (typeof old.navBlur === 'number' ? old.navBlur : 6) }));
            await log(env, 'تعديل إعدادات الموقع');
            return json({ ok: true });
        }
        if (path === '/admin/announce' && m === 'POST') {
            if (!onlyKeys(b, ['text']) || typeof b.text !== 'string' || b.text.length > 80) return json({ error: 'text must be a string (max 80 characters)' }, 400);
            const t = b.text.trim();
            if (!t) return json({ error: 'text required' }, 400);
            await env.ZEST.put('push:msg', t, { expirationTtl: 3600 });
            await log(env, 'إشعار مخصص: ' + t);
            return json({ ok: true });
        }
        if (path === '/admin/links' && m === 'GET')
            return json(await Promise.all(releases.slice(0, 20).map(async (r) => {
                try {
                    const x = await fetch(r.url, { method: 'HEAD', signal: AbortSignal.timeout(8000) });
                    return { name: r.name, ok: x.ok, status: x.status };
                }
                catch (e) {
                    return { name: r.name, ok: false, status: 0 };
                }
            })));
        if (path === '/admin/publish' && m === 'POST') {
            if (!onlyKeys(b, ['text', 'image', 'chat', 'thread']) || typeof b.text !== 'string' || (b.image !== undefined && typeof b.image !== 'string') || b.text.length > 12000 || (b.image || '').length > 2048) return json({ error: 'invalid publish payload' }, 400);
            // optional destination: a chat (@channel or numeric id) and a topic (forum thread) id; without them the saved channel is used
            if ((b.chat !== undefined && (typeof b.chat !== 'string' || !/^(@[A-Za-z0-9_]{4,64}|-?\d{5,20})$/.test(b.chat.trim()))) || (b.thread !== undefined && (!Number.isInteger(b.thread) || b.thread < 1 || b.thread > 2147483647))) return json({ error: 'invalid publish payload' }, 400);
            const saved = (await cfg(env)).channel, channel = (b.chat || '').trim() || saved, thread = b.thread, text = b.text.trim(), image = (b.image || '').trim();
            if (!channel || !env.TG_TOKEN)
                return json({ ok: false, error: !channel ? 'اسم القناة مش محفوظ' : 'TG_TOKEN ناقص' });
            if (!text)
                return json({ ok: false, error: 'الرسالة فاضية' });
            const html = toHtml(text);
            if (/^https:/.test(image))
                await env.ZEST.put('site:image', image); // the bot reuses it
            const tg = (method, extra) => fetch(`https://api.telegram.org/bot${env.TG_TOKEN}/${method}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ chat_id: channel, parse_mode: 'HTML', ...(thread ? { message_thread_id: thread } : {}), ...extra }) }).then(r => r.json()).catch(() => ({}));
            const noPreview = { link_preview_options: { is_disabled: true } };
            // a photo with the text as its caption (Telegram allows 1024 visible characters); longer text follows as a second message
            const visible = html.replace(/<[^>]+>/g, '').replace(/&(?:amp|lt|gt|quot);/g, 'x').length;
            let x = {}, photo = false;
            if (/^https:/.test(image)) {
                x = await tg('sendPhoto', visible <= 1024 ? { photo: image, caption: html } : { photo: image });
                photo = !!x.ok;
                if (photo && visible > 1024)
                    x = await tg('sendMessage', { text: html, ...noPreview });
            }
            if (!photo && !x.ok)
                x = await tg('sendMessage', { text: html, ...noPreview }); // no image, or the photo was refused: plain text
            if (x.ok)
                await log(env, 'نشر في القناة: ' + text.split('\n')[0].slice(0, 60));
            return json({ ok: !!x.ok, error: x.description });
        }
        if (path === '/admin/log' && m === 'GET') {
            const { keys } = await env.ZEST.list({ prefix: 'log:', limit: 30 });
            return json(await Promise.all(keys.map(k => env.ZEST.get(k.name, 'json'))));
        }
        if (path === '/admin/team' && m === 'GET') {
            const limitRaw = url.searchParams.get('limit');
            const cursor = url.searchParams.get('cursor') || undefined;
            if (limitRaw !== null || cursor) {
                const limit = Number(limitRaw || 25);
                if (!Number.isInteger(limit) || limit < 1 || limit > 100 || (cursor && cursor.length > 1024)) return json({ error: 'bad pagination parameters' }, 400);
                const page = await env.ZEST.list({ prefix: 'team:', limit, cursor });
                const items = await Promise.all(page.keys.map(async (k) => ({ id: k.name.slice(5), ...await env.ZEST.get(k.name, 'json') })));
                return json({ items, next_cursor: page.list_complete ? null : page.cursor });
            }
            const { keys } = await env.ZEST.list({ prefix: 'team:', limit: 1000 });
            return json(await Promise.all(keys.map(async (k) => ({ id: k.name.slice(5), ...await env.ZEST.get(k.name, 'json') }))));
        }
        if (path === '/admin/team' && m === 'POST') {
            if (!onlyKeys(b, ['name', 'role']) || typeof b.name !== 'string' || (b.role !== undefined && !['editor', 'viewer'].includes(b.role))) return json({ error: 'invalid team member payload' }, 400);
            const name = b.name.trim();
            if (!name || name.length > 40) return json({ error: 'name required (max 40 characters)' }, 400);
            const role = b.role || 'editor';
            const t = 'zm_' + [...crypto.getRandomValues(new Uint8Array(24))].map(x => x.toString(16).padStart(2, '0')).join('');
            await env.ZEST.put('team:' + await sha(t), JSON.stringify({ name, role }));
            await log(env, 'عضو جديد: ' + name + ' (' + role + ')');
            return json({ token: t, role });
        }
        if (path.startsWith('/admin/team/') && m === 'DELETE') {
            const id = path.slice('/admin/team/'.length);
            if (!/^[a-f0-9]{64}$/.test(id)) return json({ error: 'bad team member id' }, 400);
            await env.ZEST.delete('team:' + id);
            await log(env, 'حذف عضو');
            return json({ ok: true });
        }
        return json({ error: 'not found' }, 404);
    }
};
// Telegram sits in front of the admin API
