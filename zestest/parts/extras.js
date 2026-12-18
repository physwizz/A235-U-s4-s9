// ======================================================================
// 2) EXTRAS (old worker2): /stats /latest, failed-login alert, trash
// ======================================================================
import { rlHit } from '../limiter.js';
export const extrasPart = (() => {
// sits in front of "zestest": bot commands, failed-login alert, trash. Everything else is passed through.
const CORS = { 'Access-Control-Allow-Methods': 'GET,POST,PUT,DELETE,OPTIONS', 'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Reauth, Idempotency-Key' };
const json = (d, status = 200) => new Response(JSON.stringify(d), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...CORS } });

async function send(env, text) {
  const chat = await env.ZEST.get('tg:chat');
  if (!env.TG_TOKEN || !chat) return;
  await fetch(`https://api.telegram.org/bot${env.TG_TOKEN}/sendMessage`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ chat_id: chat, text: text.slice(0, 4000) }) });
}

// must match tgSecret() in zestest
async function secret(env) {
  const h = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('zest-hook:' + env.TG_TOKEN));
  return btoa(String.fromCharCode(...new Uint8Array(h))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '').slice(0, 40);
}

async function list(env, prefix) {
  const out = [];
  let cursor;
  do {
    const r = await env.ZEST.list({ prefix, cursor });
    out.push(...r.keys);
    cursor = r.list_complete ? null : r.cursor;
  } while (cursor);
  return (await Promise.all(out.map((k) => env.ZEST.get(k.name, 'json')))).filter(Boolean);
}

async function command(env, cmd) {
  const rel = (await list(env, 'rel:')).sort((a, b) => b.date - a.date);
  if (cmd === '/latest') {
    const r = rel[0];
    return r ? [r.name, r.info, r.url].filter(Boolean).join('\n') : 'لسه مفيش إصدارات.';
  }
  const subs = await env.ZEST.list({ prefix: 'sub:' });
  return `📊 الإصدارات: ${rel.length}\nالتحميلات: ${rel.reduce((n, r) => n + (r.dl || 0), 0)}\nالمشتركين: ${subs.keys.length}${subs.list_complete ? '' : '+'}`;
}

// one alert per hour once 5 rejected admin requests pile up (exact: the counter is a Durable Object)
async function failed(env) {
  const h = Math.floor(Date.now() / 3600000);
  const { count: n } = await rlHit(env, 'alerth:' + h, 3700);
  if (n === 5) await send(env, '⚠️ فيه 5 محاولات دخول مرفوضة على لوحة الأدمن في الساعة دي.');
}

return {
  async fetch(request, env, ctx) {
    const path = new URL(request.url).pathname.replace(/\/+$/, '') || '/', m = request.method;
    if (m === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });

    if (path === '/tg/hook' && m === 'POST' && env.TG_TOKEN && request.headers.get('X-Telegram-Bot-Api-Secret-Token') === await secret(env)) {
      const u = await request.clone().json().catch(() => ({})), msg = u.message || {};
      const cmd = String(msg.text || '').split(/[\s@]/)[0];
      if ((cmd === '/stats' || cmd === '/latest') && String(msg.chat?.id) === await env.ZEST.get('tg:chat')) {
        ctx.waitUntil(command(env, cmd).then((t) => send(env, t)));
        return json({ ok: true });
      }
    }
    if (!path.startsWith('/admin/')) return env.CORE.fetch(request);

    // every admin route is authorised by zestest itself
    const trash = path.match(/^\/admin\/trash(?:\/([\w-]+))?$/);
    if (trash) {
      const check = await env.CORE.fetch(new Request(new URL('/admin/releases', request.url), { headers: request.headers }));
      if (!check.ok) {
        if (check.status === 401) ctx.waitUntil(failed(env));
        return check;
      }
      const id = trash[1];
      if (!id && m === 'GET') return json(await list(env, 'trash:'));
      if (id && m === 'POST') {
        const r = await env.ZEST.get('trash:' + id, 'json');
        if (!r) return json({ error: 'not found' }, 404);
        await env.ZEST.put('rel:' + id, JSON.stringify(r));
        await env.ZEST.delete('trash:' + id);
        return json({ ok: true });
      }
      return json({ error: 'not found' }, 404);
    }
    const del = m === 'DELETE' && path.match(/^\/admin\/releases\/([\w-]+)$/);
    const old = del ? await env.ZEST.get('rel:' + del[1], 'json') : null;
    // save the copy before deleting; it is removed again if the delete is refused
    const auth = old ? await env.CORE.fetch(new Request(new URL('/admin/releases', request.url), { headers: request.headers })) : null;
    if (auth && !auth.ok) {
      if (auth.status === 401) ctx.waitUntil(failed(env));
      return auth;
    }
    if (old) await env.ZEST.put('trash:' + del[1], JSON.stringify(old), { expirationTtl: 30 * 86400 });
    const res = await env.CORE.fetch(request);
    if (res.status === 401) ctx.waitUntil(failed(env));
    return res;
  }
};
})();
