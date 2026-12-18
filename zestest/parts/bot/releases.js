// Auto release posts to channel/groups
import { cfg, toHtml } from './core-shared.js';
import { AU_DEF, cfgGet, cfgSet, coverImg, siteOrigin } from './stats-shared.js';
import { buildPost, tgCall } from './telegram.js';

// ---------- 2) auto release posts ----------
export async function getReleases(env, origin) {
    const r = await env.NEXT.fetch(new Request(new URL('/roms', origin || 'https://zest.invalid')));
    if (!r.ok)
        throw new Error('Could not read the releases list (' + r.status + ')');
    const j = await r.json().catch(() => []);
    return (Array.isArray(j) ? j : []).filter(x => x && x.id && x.name).sort((a, b) => new Date(b.date || 0) - new Date(a.date || 0));
}
export function relText(r, origin) {
    const link = origin ? origin + '/dl/' + r.id + '?ref=telegram' : r.url;
    return { text: buildPost(r, link), link };
}
// one post: cover image + text, with a Download button under it
export async function sendPost(env, chat, html, image, link) {
    const kb = /^https:/.test(link || '') ? { reply_markup: { inline_keyboard: [[{ text: '⬇️ Download', url: link }]] } } : {};
    const base = { chat_id: chat, parse_mode: 'HTML' }, visible = html.replace(/<[^>]+>/g, '').replace(/&(?:amp|lt|gt|quot);/g, 'x').length;
    if (/^https:/.test(image || '')) {
        const x = await tgCall(env, 'sendPhoto', visible <= 1024 ? { ...base, photo: image, caption: html, ...kb } : { ...base, photo: image });
        if (x.ok)
            return visible <= 1024 ? x : await tgCall(env, 'sendMessage', { ...base, text: html, link_preview_options: { is_disabled: true }, ...kb });
    }
    return tgCall(env, 'sendMessage', { ...base, text: html, link_preview_options: { is_disabled: true }, ...kb });
}
// posts one release to the channel and/or the groups chosen in the settings. Returns what worked and what did not.
export async function announceRelease(env, r, origin, a) {
    const { text, link } = relText(r, origin);
    if (text.length > 4096)
        return { ok: [], bad: ['post is longer than 4096 characters'] };
    const html = toHtml(text), image = await coverImg(env), ok = [], bad = [];
    if (a.ch) {
        const ch = (await cfg(env)).channel;
        if (!ch)
            bad.push('channel: not set (Settings → channel)');
        else {
            const x = await sendPost(env, ch, html, image, link);
            (x.ok ? ok : bad).push(x.ok ? 'channel' : 'channel: ' + (x.description || 'failed'));
        }
    }
    if (a.grp)
        for (const g of (await env.ZEST.list({ prefix: 'grp:' })).keys) {
            const title = (await env.ZEST.get(g.name)) || g.name.slice(4), x = await sendPost(env, g.name.slice(4), html, image, link);
            (x.ok ? ok : bad).push(x.ok ? 'group ' + title : 'group ' + title + ': ' + (x.description || 'failed'));
        }
    return { ok, bad };
}
// runs from the hourly cron and right after a release is added through the admin API
export async function autoAnnounce(env, origin) {
    if (!env.TG_TOKEN)
        return;
    const a = await cfgGet(env, 'bot:auto', AU_DEF);
    if (!a.on || !a.base)
        return;
    const o = await siteOrigin(env) || origin || '';
    const rels = await getReleases(env, o), seen = new Set(a.seen || []);
    const fresh = rels.filter(r => !seen.has(r.id)).slice(0, 3).reverse(); // oldest first, never more than 3 at once
    if (!fresh.length)
        return;
    // mark as seen BEFORE posting so the instant trigger and the cron never post the same release twice
    await cfgSet(env, 'bot:auto', { ...a, seen: rels.map(r => r.id).slice(0, 100) });
    const owner = await env.ZEST.get('tg:chat');
    for (const r of fresh) {
        const res = await announceRelease(env, r, o, a);
        if (owner)
            await tgCall(env, 'sendMessage', { chat_id: owner, disable_notification: true, text: `🎉 Auto-posted “${r.name}”\n` + (res.ok.length ? '✅ ' + res.ok.join(', ') : '') + (res.bad.length ? '\n⚠️ ' + res.bad.join('\n⚠️ ') : '') });
    }
}
