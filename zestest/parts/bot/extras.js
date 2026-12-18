// Audit log, /old, forced join, Stars donations, Mini App, invite sources, uptime, /tldr
import { QZ_CMDS, groupIds } from './games.js';
import { hEsc, isGroupChat } from './group-shared.js';
import { GUARD_CMDS, groupSay, isProtected, ownerSay } from './guard.js';
import { ALL_PERMS, MOD_CMDS, NO_PERMS, mention } from './moderation.js';
import { mlUser } from './modlog.js';
import { PT_CMDS, shortName } from './points.js';
import { getReleases } from './releases.js';
import { WK_DEF, cairo, cfgGet, cfgSet, dayStr, siteOrigin, sleep } from './stats-shared.js';
import { SP_CMDS, plain, underLimit, when } from './support.js';
import { tgCall } from './telegram.js';
import { openRouter } from './openrouter.js';

// ===== Part 5 (English): audit log, /old, forced join, Stars donations, Mini App, invite sources, downtime alerts, /tldr, weekly summary =====
// Everything is switched on/off from /menu → 🧩 More tools (private chat). Texts are English only.
// KV: bot:x5 (switches + settings)  bot:audit (last 300 commands)  bot:don (donations)  bot:inv (invite links)
//     bot:up (site/download status)  bot:x5s (last weekly summary date)  ms:<chat> (message samples, kept 9 days)
//     sp:<chat>:<user> (member waiting to join the channel)
export const X5_DEF = { audit: true, old: true, sub: false, donate: true, mini: false, invite: true, uptime: false, tldr: false, wsum: false, wpub: false, trans: false, chat: false, chan: '', title: '', curl: '', url: '' };
export const X5_ITEMS = [['audit', '📋 Audit log'], ['old', '📦 /old'], ['sub', '📢 Forced join'], ['donate', '💝 Donations'], ['mini', '📱 Mini App'], ['invite', '🔗 Invite links'], ['uptime', '🩺 Downtime'], ['tldr', '📝 /tldr'], ['wsum', '🧠 Weekly topics'], ['trans', '🌍 Channel translation'], ['chat', '💬 AI chat']];
export const X5_CMDS = ['ask', 'old', 'tldr', 'donate', 'supporters', 'app', 'invite', 'sources', 'audit', 'health'];
export const X5_MENU = [['ask', 'Ask the AI: /ask your question'], ['old', 'Older releases'], ['tldr', 'Summary of the last messages: /tldr 50'], ['donate', 'Support the project with Telegram Stars'], ['supporters', 'Our supporters'], ['app', 'Open the Mini App'], ['invite', 'Named invite link: /invite youtube'], ['sources', 'Where new members came from']];
const AI_MODELS = ['@cf/meta/llama-3.3-70b-instruct-fp8-fast', '@cf/meta/llama-3.1-8b-instruct'];
export const DON_AMOUNTS = [25, 50, 100, 250];
const KNOWN_CMDS = new Set([...SP_CMDS, ...QZ_CMDS, ...PT_CMDS, ...GUARD_CMDS, ...MOD_CMDS, ...X5_CMDS, 'rules', 'setrules', 'welcome', 'setwelcome', 'welcometest', 'welcomelang', 'save', 'get', 'notes', 'saved', 'clear', 'del', 'top', 'leaderboard', 'alltop', 'menu', 'new', 'stats', 'latest', 'lang', 'cancel', 'start']);
const x5Date = ts => new Date(ts).toLocaleDateString('en-GB', { timeZone: 'Africa/Cairo', day: 'numeric', month: 'short', year: 'numeric' });
export const x5Reply_ = (m, group) => group ? { disable_notification: true, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } } : {};
// ---------- 19) command audit log ----------
const AUD = [];
let audT = false;
async function auditFlush(env) {
    audT = false;
    const add = AUD.splice(0);
    if (!add.length)
        return;
    const old = await env.ZEST.get('bot:audit', 'json') || [];
    await env.ZEST.put('bot:audit', JSON.stringify(old.concat(add).slice(-300)));
}
export function auditNote(env, ctx, m, c) {
    if (!m.from || !KNOWN_CMDS.has(c.c))
        return;
    AUD.push([Date.now(), m.from.id, shortName(m.from), c.c === 'start' && c.a ? 'start ' + c.a.split(/\s/)[0].slice(0, 20) : c.c, isGroupChat(m.chat) ? (m.chat.title || 'group').slice(0, 30) : 'private']);
    if (!audT) {
        audT = true;
        ctx.waitUntil(sleep(20000).then(() => auditFlush(env)).catch(() => { }));
    }
}
export async function auditLines(env, n = 25) {
    await auditFlush(env).catch(() => { });
    const a = await env.ZEST.get('bot:audit', 'json') || [];
    return a.slice(-n).reverse().map(([t, id, name, cmd, where]) => `${when(t)} • ${name} • /${cmd} • ${where}`);
}
// ---------- 2) /old: release archive ----------
const OLD_PAGE = 10;
export async function oldPage(env, page) {
    const rels = (await getReleases(env, await siteOrigin(env))).slice(1), pages = Math.max(1, Math.ceil(rels.length / OLD_PAGE));
    page = Math.min(Math.max(0, page), pages - 1);
    const origin = await siteOrigin(env);
    const rows = rels.slice(page * OLD_PAGE, (page + 1) * OLD_PAGE).map(r => {
        const link = origin ? origin + '/dl/' + r.id + '?ref=telegram' : r.url, d = r.date ? x5Date(r.date) : '';
        return `• <a href="${hEsc(link)}">${hEsc(r.name)}</a>${d && d !== 'Invalid Date' ? ' — ' + d : ''}`;
    });
    const text = rels.length ? `📦 <b>Older releases</b> (${rels.length})\n\n${rows.join('\n')}` : '📦 No older releases yet. /latest shows the newest one.';
    const nav = [];
    if (page > 0)
        nav.push({ text: '◀️ Newer', callback_data: 'x5o:' + (page - 1) });
    if (page < pages - 1)
        nav.push({ text: 'Older ▶️', callback_data: 'x5o:' + (page + 1) });
    return { text, markup: nav.length ? { inline_keyboard: [nav] } : undefined };
}
// ---------- 6) forced channel join ----------
const SUBOK = new Map();
// true = subscribed, false = not, null = Telegram could not tell (bot not admin in the channel)
async function isSubscribed(env, x, uid) {
    const k = x.chan + ':' + uid, t = SUBOK.get(k);
    if (t && Date.now() - t < 3600000)
        return true;
    const r = await tgCall(env, 'getChatMember', { chat_id: x.chan, user_id: uid });
    if (!r.ok)
        return null;
    const s = r.result.status, ok = ['creator', 'administrator', 'member'].includes(s) || (s === 'restricted' && r.result.is_member);
    if (ok) {
        if (SUBOK.size > 5000)
            SUBOK.clear();
        SUBOK.set(k, Date.now());
    }
    return ok;
}
async function subMute(env, chat, user, x) {
    const key = `sp:${chat.id}:${user.id}`;
    const r = await tgCall(env, 'restrictChatMember', { chat_id: chat.id, user_id: user.id, permissions: NO_PERMS });
    if (!r.ok) {
        if (underLimit('sub:noadmin:' + chat.id, 1, 21600000))
            await ownerSay(env, `⚠️ <b>Forced join</b>: I could not mute ${mlUser(user)} in ${hEsc(chat.title || chat.id)}. Make me a group admin with “Ban users”.`);
        return;
    }
    if (await env.ZEST.get(key))
        return;
    const p = await plain(env, chat.id, `${mention(user)}, please join our channel first, then tap “I joined”. You will be able to write right after.`, { disable_notification: true, reply_markup: { inline_keyboard: [[{ text: '📢 Join the channel', url: x.curl || 'https://t.me/' + String(x.chan).replace(/^@/, '') }], [{ text: '✅ I joined', callback_data: `x5v:${chat.id}:${user.id}` }]] } });
    await env.ZEST.put(key, JSON.stringify({ p: p.result?.message_id || 0 }), { expirationTtl: 30 * 86400 });
}
export async function subCheckUser(env, chat, user, x, delMsg) {
    if (user.is_bot || user.id === 777000 || await isProtected(env, chat.id, user))
        return false;
    const ok = await isSubscribed(env, x, user.id);
    if (ok === null) {
        if (underLimit('sub:nochan', 1, 21600000))
            await ownerSay(env, '⚠️ <b>Forced join</b> is on, but I cannot read the channel members. Make me an admin of the channel.');
        return false;
    }
    if (ok)
        return false;
    if (delMsg)
        await tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: delMsg });
    await subMute(env, chat, user, x);
    return true;
}
export async function subVerify(env, q) {
    const [, gid, uid] = String(q.data).split(':'), x = await cfgGet(env, 'bot:x5', X5_DEF);
    const say = (text, alert = true) => tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id, text, show_alert: alert });
    if (String(q.from.id) !== uid)
        return say('This button is not for you.');
    if (!x.chan)
        return say('Done.');
    const ok = await isSubscribed(env, x, +uid);
    if (ok === null)
        return say('I cannot check right now. Please try again in a minute.');
    if (!ok)
        return say('I do not see you in the channel yet. Join it, then tap again.');
    const info = await tgCall(env, 'getChat', { chat_id: +gid });
    await tgCall(env, 'restrictChatMember', { chat_id: +gid, user_id: +uid, permissions: { ...ALL_PERMS, ...(info.result?.permissions || {}) } });
    await env.ZEST.delete(`sp:${gid}:${uid}`);
    if (q.message)
        await tgCall(env, 'deleteMessage', { chat_id: +gid, message_id: q.message.message_id });
    return say('Thank you! You can write now ✅', false);
}
export async function setSubChannel(env, fm, text) {
    const fo = fm.forward_origin?.chat || fm.forward_from_chat, raw = fo ? fo.id : text.trim();
    if (!fo && !/^(-?\d{5,}|@\w{4,})$/.test(raw))
        return '❌ Forward a message from the channel, or send its @username / numeric ID.';
    const info = await tgCall(env, 'getChat', { chat_id: raw });
    if (!info.ok || info.result.type !== 'channel')
        return '❌ I cannot find that channel. Add the bot there as an admin first, then try again.\n' + (info.description || '');
    const me = await tgCall(env, 'getChatMember', { chat_id: info.result.id, user_id: +env.TG_TOKEN.split(':')[0] });
    if (me.result?.status !== 'administrator')
        return '❌ The bot must be an admin of the channel (it needs it to see who joined).';
    let url = info.result.username ? 'https://t.me/' + info.result.username : info.result.invite_link || '';
    if (!url) {
        const l = await tgCall(env, 'exportChatInviteLink', { chat_id: info.result.id });
        url = l.result || '';
    }
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    await cfgSet(env, 'bot:x5', { ...x, chan: String(info.result.id), title: (info.result.title || info.result.username || '').slice(0, 60), curl: url });
    return `✅ Channel saved: ${info.result.title || info.result.username}`;
}
// ---------- 8) donations with Telegram Stars ----------
export async function sendDonateOptions(env, chat, m) {
    await plain(env, chat, '💝 <b>Support Project Zest</b>\n\nPay with Telegram Stars inside Telegram: no bank account, no PayPal. Pick an amount, or send <code>/donate 75</code> for your own.\nSupporters are listed in /supporters.', { reply_markup: { inline_keyboard: [DON_AMOUNTS.map(a => ({ text: `⭐ ${a}`, callback_data: 'x5d:' + a }))] } });
}
export async function sendInvoice(env, chat, user, amount) {
    return tgCall(env, 'sendInvoice', { chat_id: chat, title: 'Support Project Zest', description: `Thank you! ${amount} Stars help keep the ROM and this community running.`, payload: `don:${user.id}:${amount}`, currency: 'XTR', prices: [{ label: 'Support', amount }] });
}
export async function donationPaid(env, m) {
    const p = m.successful_payment, amount = p.total_amount || 0, u = m.from;
    const d = await env.ZEST.get('bot:don', 'json') || { t: 0, n: 0, u: {} };
    const e = d.u[u.id] || (d.u[u.id] = [shortName(u), 0, 0, 0]);
    e[0] = shortName(u);
    e[1] += amount;
    e[2]++;
    e[3] = Date.now();
    d.t += amount;
    d.n++;
    await env.ZEST.put('bot:don', JSON.stringify(d));
    await plain(env, m.chat.id, `💝 Thank you ${mention(u)}! Your ${amount} ⭐ were received. You are now listed in /supporters.`);
    await ownerSay(env, `💝 <b>New donation</b>: ${amount} ⭐ from ${mlUser(u)}\nTotal: ${d.t} ⭐ from ${Object.keys(d.u).length} supporters.`);
}
export async function supportersText(env) {
    const d = await env.ZEST.get('bot:don', 'json');
    const rows = Object.values(d?.u || {}).sort((a, b) => b[1] - a[1]);
    if (!rows.length)
        return '💝 <b>Supporters</b>\n\nNo supporters yet. Be the first: /donate';
    return `💝 <b>Supporters</b> (${rows.length})\n\n` + rows.slice(0, 30).map(([n, s], i) => `${['🥇', '🥈', '🥉'][i] || '▫️'} ${hEsc(n)} — ${s} ⭐`).join('\n') + (rows.length > 30 ? `\n…and ${rows.length - 30} more` : '') + '\n\nThank you! Want to join them? /donate';
}
// ---------- 9) Mini App ----------
export const siteUrl = (env, x) => (x.url || env.SITE_URL || '').replace(/\/+$/, '');
export async function applyMiniApp(env, x) {
    const url = siteUrl(env, x);
    if (x.mini && /^https:\/\//.test(url))
        return tgCall(env, 'setChatMenuButton', { menu_button: { type: 'web_app', text: 'Open Zest', web_app: { url } } });
    return tgCall(env, 'setChatMenuButton', { menu_button: { type: 'default' } });
}
// ---------- 16) invite link sources ----------
export async function makeSource(env, chat, name) {
    const r = await tgCall(env, 'createChatInviteLink', { chat_id: chat, name: name.slice(0, 32) });
    if (!r.ok)
        return { err: r.description || 'Telegram refused' };
    const d = await env.ZEST.get('bot:inv', 'json') || { links: {} };
    d.links[r.result.invite_link] = { n: name.slice(0, 32), c: chat, j: 0, t: Date.now() };
    await env.ZEST.put('bot:inv', JSON.stringify(d));
    return { link: r.result.invite_link };
}
export async function sourcesText(env) {
    const d = await env.ZEST.get('bot:inv', 'json'), rows = Object.values(d?.links || {}).sort((a, b) => b.j - a.j);
    if (!rows.length)
        return 'No named links yet. In the group (admins): /invite youtube';
    const total = rows.reduce((s, r) => s + r.j, 0);
    return `🔗 Where new members came from (${total} joins)\n\n` + rows.map((r, i) => `${['🥇', '🥈', '🥉'][i] || '▫️'} ${r.n} — ${r.j} joins (since ${x5Date(r.t)})`).join('\n');
}
export async function inviteJoin(u, env) {
    const cm = u.chat_member, link = cm?.invite_link?.invite_link;
    if (!link || !isGroupChat(cm.chat))
        return;
    const out = x => ['left', 'kicked'].includes(x?.status) || (x?.status === 'restricted' && x.is_member === false);
    const inside = x => x?.status === 'member' || (x?.status === 'restricted' && x.is_member !== false);
    if (!out(cm.old_chat_member) || !inside(cm.new_chat_member) || cm.new_chat_member.user?.is_bot)
        return;
    const d = await env.ZEST.get('bot:inv', 'json');
    if (!d?.links?.[link])
        return;
    d.links[link].j++;
    await env.ZEST.put('bot:inv', JSON.stringify(d));
}
// ---------- 27) downtime alerts ----------
async function probe(url, range) {
    const once = async () => {
        try {
            const r = await fetch(url, { headers: range ? { Range: 'bytes=0-0' } : {}, redirect: 'follow', signal: AbortSignal.timeout(10000) });
            r.body?.cancel().catch(() => { });
            // 401/403/405/429: the host blocks bots, but it is alive
            return r.status === 404 || r.status === 410 || r.status >= 500 ? 'HTTP ' + r.status : '';
        }
        catch (e) {
            return 'no response';
        }
    };
    let e = await once();
    if (e) {
        await sleep(3000);
        e = await once();
    }
    return e;
}
export async function uptimeCheck(env, notify = true) {
    const x = await cfgGet(env, 'bot:x5', X5_DEF), targets = [], site = siteUrl(env, x);
    if (/^https?:\/\//.test(site))
        targets.push(['site', 'Website', site, false]);
    try {
        const r = (await getReleases(env, await siteOrigin(env)))[0];
        if (r && /^https?:\/\//.test(r.url || ''))
            targets.push(['dl', 'Download link (' + r.name + ')', r.url, true]);
    }
    catch { }
    const st = await env.ZEST.get('bot:up', 'json') || { s: {} }, res = [];
    for (const [id, label, url, range] of targets) {
        const err = await probe(url, range), prev = st.s[id] || { ok: true, url };
        const now = { ok: !err, url, err, t: Date.now(), since: prev.ok === !err && prev.since ? prev.since : Date.now() };
        // alert only when the state changes (or when the link itself changed and is down)
        if (notify && (prev.ok !== now.ok || (!now.ok && prev.url !== url))) {
            await ownerSay(env, now.ok ? `✅ <b>${hEsc(label)} is back up</b>\n${hEsc(url)}` : `🚨 <b>${hEsc(label)} is down</b> (${hEsc(err)})\n${hEsc(url)}\nChecked twice, 3 seconds apart.`);
        }
        st.s[id] = now;
        res.push([label, now]);
    }
    await env.ZEST.put('bot:up', JSON.stringify(st));
    return res;
}
export async function uptimeTick(env) {
    if (!env.TG_TOKEN || !(await cfgGet(env, 'bot:x5', X5_DEF)).uptime)
        return;
    await uptimeCheck(env, true);
}
// ---------- 15) /tldr and 26) weekly topics: message samples + Workers AI ----------
// Short text samples of group messages are kept for 9 days (only while one of the two switches is on).
const MSB = new Map();
async function mergeSamples(env, chat, b) {
    const d = await env.ZEST.get('ms:' + chat, 'json') || { r: [], w: { s: [], n: 0 } };
    const r = (d.r || []).concat(b.r).slice(-60), w = d.w || { s: [], n: 0 };
    for (const it of b.w) {
        w.n++;
        if (w.s.length < 150)
            w.s.push(it);
        else {
            const j = Math.floor(Math.random() * w.n);
            if (j < 150)
                w.s[j] = it;
        }
    }
    await env.ZEST.put('ms:' + chat, JSON.stringify({ r, w }), { expirationTtl: 9 * 86400 });
    return { r, w };
}
async function flushSamples(env, chat) {
    const b = MSB.get(chat);
    if (!b || (!b.r.length && !b.w.length))
        return;
    MSB.set(chat, { r: [], w: [], t: Date.now() });
    await mergeSamples(env, chat, b);
}
export function sampleNote(env, ctx, m, x) {
    if (!x.tldr && !x.wsum)
        return;
    const text = (m.text || m.caption || '').replace(/\s+/g, ' ').trim();
    if (text.length < 3 || text[0] === '/' || !m.from || m.from.is_bot || m.from.id === 777000)
        return;
    const chat = m.chat.id, b = MSB.get(chat) || { r: [], w: [], t: 0 }, it = [Date.now(), shortName(m.from), text.slice(0, 220)];
    b.r.push(it);
    if (x.wsum && text.length >= 20)
        b.w.push(it);
    MSB.set(chat, b);
    if (b.r.length >= 20 || (Date.now() - b.t > 180000 && b.r.length))
        ctx.waitUntil(flushSamples(env, chat).catch(() => { }));
}
async function aiSummarize(env, system, user) {
    if (!env.AI)
        throw new Error('no_ai');
    const or = await openRouter(env, [{ role: 'system', content: system }, { role: 'user', content: user }]);
    if (or)
        return or;
    let err;
    for (const model of AI_MODELS) {
        try {
            const r = await env.AI.run(model, { messages: [{ role: 'system', content: system }, { role: 'user', content: user }], max_tokens: 700 });
            const t = String(typeof r === 'string' ? r : ((r?.response ?? r?.result?.response ?? r?.choices?.[0]?.message?.content) || '')).trim();
            if (t)
                return t;
        }
        catch (e) {
            err = e;
        }
    }
    throw err || new Error('empty answer');
}
const TLDR_SYS = 'You summarize Telegram group chats for someone who missed the conversation. Write the summary in the language most of the messages are written in. Give 3 to 6 short bullet points (start each line with "•") covering the main topics, any decisions or answers, and any questions still unanswered. Do not invent anything. No intro line, no markdown, no headings.';
const WEEK_SYS = 'You write a weekly digest of a Telegram group from a random sample of its messages. Write it in the language most of the messages are written in. List the 5 most discussed topics, one short line each (start each line with "•"), then one line "Common questions:" with recurring questions or problems if there are any. Do not invent anything. No intro line, no markdown, no headings.';
export async function tldrCommand(env, ctx, m, c) {
    const chat = m.chat, say = text => plain(env, chat.id, text, x5Reply_(m, true));
    if (!isGroupChat(chat))
        return void await say('ℹ️ /tldr works inside the group.');
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    if (!x.tldr)
        return void await say('ℹ️ /tldr is turned off.');
    if (!underLimit('tl:' + chat.id, 1, 60000))
        return;
    if (!env.AI)
        return void await say('⚠️ The summary needs Workers AI. The owner has to add the AI binding.');
    await flushSamples(env, chat.id).catch(() => { });
    const d = await env.ZEST.get('ms:' + chat.id, 'json'), n = Math.min(60, Math.max(10, parseInt(c.a) || 50)), rows = (d?.r || []).slice(-n);
    if (rows.length < 8)
        return void await say('ℹ️ Not enough messages yet. I only keep messages from the moment this feature is on.');
    const text = rows.map(([, name, t]) => `${name}: ${t}`).join('\n');
    try {
        const out = await aiSummarize(env, TLDR_SYS, text);
        await say(`📝 <b>Summary of the last ${rows.length} messages</b>\n\n${hEsc(out).slice(0, 3500)}`);
    }
    catch (e) {
        await say('❌ I could not make the summary now. Please try again later.');
    }
}
export async function summaryRun(env, manual) {
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    let n = 0;
    for (const g of await groupIds(env)) {
        await flushSamples(env, g).catch(() => { });
        const d = await env.ZEST.get('ms:' + g, 'json'), s = d?.w?.s || [];
        if (s.length < 15)
            continue;
        let used = 0;
        const lines = [];
        for (const [, , t] of s) {
            if (used + t.length > 14000)
                break;
            lines.push('- ' + t);
            used += t.length;
        }
        let out;
        try {
            out = await aiSummarize(env, WEEK_SYS, lines.join('\n'));
        }
        catch {
            continue;
        }
        const title = (await env.ZEST.get('grp:' + g)) || String(g), body = `🧠 <b>Weekly topics — ${hEsc(title)}</b>\n${dayStr(6)} → ${dayStr(0)} (${s.length} messages sampled)\n\n${hEsc(out).slice(0, 3300)}`;
        await ownerSay(env, body);
        if (x.wpub && !manual)
            await groupSay(env, g, body);
        if (!manual)
            await env.ZEST.put('ms:' + g, JSON.stringify({ r: d.r || [], w: { s: [], n: 0 } }), { expirationTtl: 9 * 86400 });
        n++;
    }
    return n;
}
export async function summaryTick(env) {
    if (!env.TG_TOKEN || !env.AI)
        return;
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    if (!x.wsum)
        return;
    const w = await cfgGet(env, 'bot:weekly', WK_DEF), c = cairo(), st = await env.ZEST.get('bot:x5s', 'json') || {};
    if (c.wd !== w.day || c.hour < 20 || st.last === c.date)
        return;
    await env.ZEST.put('bot:x5s', JSON.stringify({ last: c.date }));
    await summaryRun(env, false);
}
