// Telegram API helpers: webhook, owner check, release templates, markup
import { isLang } from './lang.js';

// ===== Telegram bot =====
// Telegram control panel. Every action goes through the same /admin API as the web panel,
// so the password check, activity log and trash behave the same way.
// Stateless: a question carries a tag like [edit:ID:name] in its text, and a confirm button reads the previewed message.
// must match tgSecret() in zestest
export async function hookSecret(env) {
    const h = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('zest-hook:' + env.TG_TOKEN));
    return btoa(String.fromCharCode(...new Uint8Array(h))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '').slice(0, 40);
}
export const getLang = async (env) => { const l = await env.ZEST.get('bot:lang'); return isLang(l) ? l : 'en'; };
export const tgCall = (env, method, body) => fetch(`https://api.telegram.org/bot${env.TG_TOKEN}/${method}`, body instanceof FormData ? { method: 'POST', body } : { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
    .then(r => r.json()).catch(() => ({}));
// points Telegram here and asks for button presses too. Returns '' or Telegram's error.
// zestest calls setWebhook just before us during setup, so a "too many requests" answer is waited out.
export async function armWebhook(env, origin) {
    const url = origin + '/tg/hook', now = (await tgCall(env, 'getWebhookInfo', {})).result;
    const types = now?.allowed_updates;
    if (now?.url === url && types?.includes('callback_query') && types.includes('chat_member') && types.includes('edited_message') && types.includes('channel_post') && types.includes('edited_channel_post') && types.includes('message_reaction') && types.includes('pre_checkout_query'))
        return '';
    const body = { url, secret_token: await hookSecret(env), allowed_updates: ['message', 'edited_message', 'channel_post', 'edited_channel_post', 'callback_query', 'chat_member', 'my_chat_member', 'message_reaction', 'pre_checkout_query'] };
    let r;
    for (let i = 0; i < 3; i++) {
        r = await tgCall(env, 'setWebhook', body);
        if (r.ok)
            return '';
        if (r.error_code !== 429)
            break;
        await new Promise(done => setTimeout(done, Math.min(r.parameters?.retry_after || 1, 5) * 1000 + 200));
    }
    return r.description || 'no answer from Telegram';
}
// only the linked private chat may control the site. TG_OWNER (optional) pins it to one Telegram id.
export async function isOwner(u, env) {
    const q = u.callback_query, msg = q ? q.message : u.message, from = q ? q.from : msg?.from;
    if (!msg || !from || msg.chat?.type !== 'private' || String(from.id) !== String(msg.chat.id))
        return false;
    if (env.TG_OWNER)
        return String(from.id) === String(env.TG_OWNER).trim();
    return String(from.id) === await env.ZEST.get('tg:chat');
}
// Release post. The blocks Owner / Notes / Bugs / Downloads / Credit / Support links come from the release itself
// (admin form); a block that was never set falls back to the defaults below, an empty one is left out.
export const DEF_POST = {
    owner: '[ZesT](https://t.me/velytz)',
    notes: 'Use recommended recovery and ADB sideload to flash ProjectZesT or on TWRP',
    bugs: 'none',
    downloads: 'ROM Download | {link}',
    credit: '[BODA](https://t.me/A_BODA_0): For tester',
    support: ['ProjectZesT Updates | https://t.me/solstice081', 'ProjectZest Discussion | https://t.me/solsticedscusn', 'ProjectZest Website | https://projectzest.velytz.workers.dev'].join('\n')
};
const lines = (s) => String(s || '').replace(/\r/g, '').split('\n').map(l => l.trim()).filter(Boolean);
const cleanLabel = (s) => s.replace(/[\[\]()]/g, '').trim();
// one link per line: "Label | https://..." (or "Label https://...", a ready [Label](url), or just the url)
export function linkLines(text, link = '') {
    const out = [];
    for (const raw of lines(text)) {
        const l = raw.replace(/\{link\}/g, link);
        let m = l.match(/^\[([^\]]+)\]\((https:\/\/[^\s)]+)\)$/);
        if (!m)
            m = l.match(/^(.*?)\s*[|\s]\s*(https:\/\/\S+)$/) || l.match(/^()(https:\/\/\S+)$/);
        if (!m)
            continue;
        out.push('> [' + (cleanLabel(m[1]) || m[2].replace(/^https:\/\/(www\.)?/, '')) + '](' + m[2] + ')');
    }
    return out.join('\n');
}
// owner: a ready [Name](https://...), "Name | https://...", "Name @username" or plain text; the name becomes a link when it has one
export function ownerLine(text) {
    const l = lines(text)[0] || '';
    if (!l)
        return '';
    let m = l.match(/^\[([^\]]+)\]\((https:\/\/[^\s)]+)\)$/) || l.match(/^(.*?)\s*[|\s]\s*(https:\/\/\S+)$/);
    if (m)
        return '[' + (cleanLabel(m[1]) || m[2].replace(/^https:\/\/(www\.)?/, '')) + '](' + m[2] + ')';
    m = l.match(/^(.*?)\s*[|\s]\s*@([A-Za-z0-9_]{4,32})$/);
    if (m)
        return '[' + (cleanLabel(m[1]) || m[2]) + '](https://t.me/' + m[2] + ')';
    return cleanLabel(l);
}
const bullets = (s, empty = '') => lines(s).map(l => '> - ' + l.replace(/^[-•]\s*/, '')).join('\n') || empty;
export function buildPost(r, link) {
    // a field left empty (or never filled) is left out of the post completely
    const val = (k) => typeof r[k] === 'string' ? r[k] : '';
    const log = lines(r.changelog).map(l => '> • ' + l.replace(/^[-•]\s*/, '')).join('\n');
    const notes = bullets(val('notes')), bugs = bullets(val('bugs')), dls = linkLines(val('downloads'), link);
    const owner = ownerLine(val('owner')), device = lines(val('device'))[0] || '';
    const version = lines(r.name)[0] || '', base = lines(r.info)[0] || '';
    const credit = lines(val('credit')).map(l => '> ' + l).join('\n'), support = linkLines(val('support'));
    const head = [
        ...(owner ? ['👤 **Owner:-** ' + owner] : []),
        ...(device ? ['📱 **Device Support:-** ' + device] : []),
        ...(version ? ['🎩 **Version:-** ' + version] : []),
        ...(base ? ['⚙️ **Base:-** ' + base] : [])
    ];
    const blocks = [
        log ? ['💣 **Changelog:**', log] : null,
        notes ? ['📃 **Notes:**', notes] : null,
        bugs ? ['🐞 **Bugs:**', bugs] : null,
        dls ? ['🐳 **Downloads:**', dls] : null,
        credit ? ['**Credit:**', credit] : null,
        support ? ["Don't forget to support us:", support] : null
    ].filter(Boolean);
    const out = ['🧢 **ProjectZesT !**', ...head];
    for (const bl of blocks)
        out.push('', ...bl);
    return out.join('\n');
}
export const FIELD_KEYS = { name: 'f_name', info: 'f_info', url: 'f_url', changelog: 'f_log' };
export const short = (s, n = 40) => s.length > n ? s.slice(0, n - 1) + '…' : s;
export const hash = async (s) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))].slice(0, 8).map(x => x.toString(16).padStart(2, '0')).join('');
// Telegram apps turn **bold**, links and quotes into formatting: turn it back into the editor markup
export function toMarkup(msg) {
    const text = msg.text || '', open = {}, close = {}, quotes = [];
    [...(msg.entities || [])].sort((a, b) => b.length - a.length).forEach(e => {
        const end = e.offset + e.length;
        if (e.type === 'bold' || e.type === 'text_link') {
            (open[e.offset] = open[e.offset] || []).push(e.type === 'bold' ? '**' : '[');
            (close[end] = close[end] || []).unshift(e.type === 'bold' ? '**' : `](${e.url})`);
        }
        else if (/blockquote$/.test(e.type))
            quotes.push([e.offset, end]);
    });
    let out = '';
    for (let i = 0; i <= text.length; i++) {
        out += (close[i] || []).join('');
        if (i === text.length)
            break;
        if (quotes.some(([a, b]) => i >= a && i < b && (i === a || text[i - 1] === '\n')))
            out += '> ';
        out += (open[i] || []).join('') + text[i];
    }
    return out;
}
// new release message: name, description, link, then the changelog
export function parseRelease(text) {
    const [name = '', info = '', url = '', ...log] = text.split('\n');
    const clean = s => s.trim() === '-' ? '' : s.trim();
    return { name: name.trim(), info: clean(info), url: url.trim(), changelog: clean(log.join('\n')) };
}
