// Anonymous feedback, reports, tickets, unanswered questions, away
import { groupIds } from './games.js';
import { botName, hEsc, isGroupChat } from './group-shared.js';
import { mention, parseDur } from './moderation-shared.js';
import { mlUser } from './modlog.js';
import { isChatAdmin } from './notes.js';
import { arPanel } from './panel-ar.js';
import { shortName } from './points.js';
import { MEMC, cfgGet } from './stats-shared.js';
import { getLang, isOwner, tgCall } from './telegram.js';

// ---------- 8) support (English): anonymous feedback, reports, tickets, unanswered questions, away ----------
// Switches are in the bot menu (💬 Support). Messages for you go to the linked private chat.
// KV: bot:sup (switches)  bot:away  bot:tkn (last ticket number)  tk:<n>  tku:<user> (their tickets)
//     bot:tkopen (open ticket numbers)  rep:<chat>:<message> (open report, 7 days)  uq:<chat> (questions waiting for a reply, 2 days)
export const SP_DEF = { feedback: true, report: true, tickets: true, unanswered: false, away: true };
export const SP_ITEMS = [['feedback', '📮 Anonymous feedback'], ['report', '🚩 /report'], ['tickets', '🎫 Support tickets'], ['unanswered', '⏰ Unanswered question alert'], ['away', '💤 Away replies']];
export const SP_CMDS = ['feedback', 'ticket', 'tickets', 'report', 'away', 'back'];
const UQ_AFTER = 2 * 3600000;
const TK_MARK = '🎫 Ticket #';
export const isTicketReply = m => m.chat?.type === 'private' && !!m.reply_to_message?.from?.is_bot && String(m.reply_to_message.text || '').startsWith(TK_MARK) && !!m.text && !m.text.startsWith('/');
const msgLink = (chat, id) => `https://t.me/c/${String(chat).replace(/^-100/, '')}/${id}`;
export const when = ts => new Date(ts).toLocaleString('en-GB', { timeZone: 'Africa/Cairo', dateStyle: 'medium', timeStyle: 'short' });
const ownerChat = env => env.ZEST.get('tg:chat');
// at most `max` uses per `ms` for one key (kept in memory only)
const USE = new Map();
export function underLimit(key, max, ms) {
    const now = Date.now(), a = (USE.get(key) || []).filter(x => now - x < ms);
    if (a.length >= max)
        return false;
    if (USE.size > 5000)
        USE.clear();
    a.push(now);
    USE.set(key, a);
    return true;
}
export const plain = (env, chat, text, extra) => tgCall(env, 'sendMessage', { chat_id: chat, text: text.slice(0, 4096), parse_mode: 'HTML', link_preview_options: { is_disabled: true }, ...extra });
// ----- tickets -----
export const getTicket = (env, n) => env.ZEST.get('tk:' + n, 'json');
const putTicket = (env, n, x) => env.ZEST.put('tk:' + n, JSON.stringify(x), { expirationTtl: (x.open ? 90 : 30) * 86400 });
const ticketButtons = n => ({ inline_keyboard: [[{ text: '✍️ Reply', callback_data: 'tkr:' + n }, { text: '✅ Close', callback_data: 'tkc:' + n }]] });
const ticketNotice = (env, owner, n, x, text, title) => plain(env, owner, `${TK_MARK}${n} — ${title}\n👤 ${mention(x.from)} <code>${x.from.id}</code>\n\n${hEsc(text)}`, { reply_markup: ticketButtons(n) });
async function openTicket(env, m, text) {
    const say = t => plain(env, m.chat.id, t), owner = await ownerChat(env);
    if (!owner)
        return say('Support is not available yet.');
    const mine = await env.ZEST.get('tku:' + m.from.id, 'json') || [], open = [];
    for (const n of mine) {
        const x = await getTicket(env, n);
        if (x?.open)
            open.push(n);
    }
    if (open.length >= 3)
        return say(`You already have 3 open tickets (#${open.join(', #')}). Reply to one of my ticket messages to add details.`);
    if (!underLimit('tk:' + m.from.id, 3, 3600000))
        return say('Too many tickets. Try again in an hour.');
    let n = +(await env.ZEST.get('bot:tkn') || 0) + 1;
    while (await getTicket(env, n))
        n++;
    await env.ZEST.put('bot:tkn', String(n));
    const f = m.from, x = { open: true, t: Date.now(), from: { id: f.id, first_name: f.first_name, last_name: f.last_name, username: f.username }, log: [['user', text]] };
    await putTicket(env, n, x);
    await markTicket(env, n, true);
    await env.ZEST.put('tku:' + f.id, JSON.stringify([...open, n]), { expirationTtl: 90 * 86400 });
    await ticketNotice(env, owner, n, x, text, 'new');
    return say(`${TK_MARK}${n} is open.\nThe answer will arrive here. To add details, reply to this message.`);
}
// the owner's answer; returns a line to show the owner
export async function answerTicket(env, n, text) {
    const x = await getTicket(env, n);
    if (!x)
        return `ℹ️ Ticket #${n} was not found.`;
    const r = await plain(env, x.from.id, `${TK_MARK}${n} — answer from the admin:\n\n${hEsc(text)}\n\nTo write back, reply to this message.`);
    if (!r.ok)
        return '❌ Not delivered: ' + (r.description || 'the member may have blocked the bot.');
    x.open = true;
    x.log = [...x.log, ['admin', text.slice(0, 3000)]].slice(-20);
    await putTicket(env, n, x);
    await markTicket(env, n, true);
    return `✅ Sent to the member (ticket #${n}).`;
}
export async function closeTicket(env, n) {
    const x = await getTicket(env, n);
    if (!x?.open)
        return `ℹ️ Ticket #${n} is already closed.`;
    x.open = false;
    await putTicket(env, n, x);
    await markTicket(env, n, false);
    await plain(env, x.from.id, `${TK_MARK}${n} was closed. Send /ticket if you need more help.`);
    return `✅ Ticket #${n} closed.`;
}
const openList = async (env) => await env.ZEST.get('bot:tkopen', 'json') || [];
async function markTicket(env, n, open) {
    const a = (await openList(env)).filter(x => x !== n);
    if (open)
        a.push(n);
    await env.ZEST.put('bot:tkopen', JSON.stringify(a.slice(-200)));
}
export async function openTickets(env) {
    const rows = await Promise.all((await openList(env)).slice(0, 40).map(async (n) => [n, await getTicket(env, n)]));
    return rows.filter(x => x[1]?.open).sort((a, b) => a[0] - b[0]);
}
export async function ticketReply(u, env, m) {
    const n = +(/^🎫 Ticket #(\d+)/.exec(m.reply_to_message.text)?.[1] || 0);
    if (!n)
        return;
    if (await isOwner(u, env))
        return void await plain(env, m.chat.id, await answerTicket(env, n, m.text.slice(0, 3000)));
    if (!(await cfgGet(env, 'bot:sup', SP_DEF)).tickets)
        return;
    const x = await getTicket(env, n), owner = await ownerChat(env);
    if (!x || x.from.id !== m.from.id || !owner)
        return;
    if (!x.open)
        return void await plain(env, m.chat.id, 'This ticket is closed. Send /ticket to open a new one.');
    if (!underLimit('tkm:' + m.from.id, 10, 3600000))
        return void await plain(env, m.chat.id, 'Too many messages. Try again later.');
    const text = m.text.slice(0, 3000);
    x.log = [...x.log, ['user', text]].slice(-20);
    await putTicket(env, n, x);
    await ticketNotice(env, owner, n, x, text, 'new message');
    await plain(env, m.chat.id, '✅ Added to your ticket.');
}
// ----- away -----
export const getAway = async (env) => {
    const a = await env.ZEST.get('bot:away', 'json') || {};
    return Object.fromEntries(Object.entries(a).filter(x => x[1].until > Date.now()));
};
export async function setAway(env, from, sec, note) {
    const a = await getAway(env);
    if (sec)
        a[from.id] = { until: Date.now() + sec * 1000, note: String(note || '').slice(0, 200), username: (from.username || '').toLowerCase(), name: [from.first_name, from.last_name].filter(Boolean).join(' ') || 'The admin' };
    else
        delete a[from.id];
    await env.ZEST.put('bot:away', JSON.stringify(a));
    MEMC.delete('bot:away');
    return a;
}
// ----- watching group messages: away mentions and unanswered questions -----
const isQuestion = text => { const x = String(text || '').replace(/\S+:\/\/\S+|www\.\S+/g, '').trim(); return x.length >= 8 && !x.startsWith('/') && /[?؟]/.test(x); };
export async function supportWatch(u, env) {
    const m = u.message;
    if (!m || !env.TG_TOKEN || !isGroupChat(m.chat) || !m.from)
        return;
    const f = await cfgGet(env, 'bot:sup', SP_DEF), chat = m.chat.id, text = m.text || m.caption || '';
    const reply = m.reply_to_message && !m.reply_to_message.forum_topic_created ? m.reply_to_message : null;
    if (f.away && !m.from.is_bot) {
        const away = await cfgGet(env, 'bot:away', {}), ents = m.entities || m.caption_entities || [];
        for (const [id, a] of Object.entries(away)) {
            if (a.until <= Date.now() || String(m.from.id) === id)
                continue;
            const hit = String(reply?.from?.id) === id || ents.some(e => (e.type === 'text_mention' && String(e.user?.id) === id) || (e.type === 'mention' && a.username && text.slice(e.offset + 1, e.offset + e.length).toLowerCase() === a.username));
            if (hit && underLimit(`away:${chat}:${id}`, 1, 300000))
                await plain(env, chat, `💤 ${hEsc(a.name)} is away until ${when(a.until)} (Cairo).` + (a.note ? `\n📝 ${hEsc(a.note)}` : ''), { disable_notification: true, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } });
        }
    }
    if (!f.unanswered)
        return;
    const asks = !reply && !m.from.is_bot && !m.sender_chat && !m.is_automatic_forward && m.from.id !== 777000 && isQuestion(text);
    if (!reply && !asks)
        return;
    const key = 'uq:' + chat, list = await env.ZEST.get(key, 'json') || [];
    const save = a => a.length ? env.ZEST.put(key, JSON.stringify(a), { expirationTtl: 172800 }) : env.ZEST.delete(key);
    if (reply && text.startsWith('/'))
        return;
    if (reply) { // a reply from someone else answers the question
        const left = list.filter(q => !(q.id === reply.message_id && (q.a !== m.from.id || m.sender_chat)));
        if (left.length !== list.length)
            await save(left);
        return;
    }
    const admins = await tgCall(env, 'getChatAdministrators', { chat_id: chat });
    if (!admins.ok || admins.result.some(x => x.user.id === m.from.id))
        return;
    await save([...list, { id: m.message_id, t: Date.now(), a: m.from.id, n: shortName(m.from), x: text.slice(0, 150) }].slice(-50));
}
// hourly cron: tell the owner once about each question that has waited more than 2 hours
export async function questionsTick(env) {
    if (!env.TG_TOKEN || !(await cfgGet(env, 'bot:sup', SP_DEF)).unanswered)
        return;
    const owner = await ownerChat(env);
    if (!owner)
        return;
    for (const chat of await groupIds(env)) {
        const key = 'uq:' + chat, list = await env.ZEST.get(key, 'json') || [];
        const due = list.filter(q => Date.now() - q.t >= UQ_AFTER);
        if (!due.length)
            continue;
        const left = list.filter(q => !due.includes(q));
        if (left.length)
            await env.ZEST.put(key, JSON.stringify(left), { expirationTtl: 172800 });
        else
            await env.ZEST.delete(key);
        const rows = due.slice(-10).map(q => `• ${hEsc(q.n)}: ${hEsc(q.x)}\n${msgLink(chat, q.id)}`);
        await plain(env, owner, `⏰ <b>Waiting for a reply (${due.length})</b>\n\n${rows.join('\n\n')}`);
    }
}
// ----- commands -----
export async function supportCommand(env, u, m, c) {
    const chat = m.chat, group = isGroupChat(chat), f = await cfgGet(env, 'bot:sup', SP_DEF);
    if (!m.from)
        return;
    const say = (text, extra) => plain(env, chat.id, text, { ...(group ? { disable_notification: true, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } } : {}), ...extra });
    const del = () => tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: m.message_id });
    const name = c.c === 'start' ? c.a : c.c;
    if (name === 'tickets') {
        if (!await isOwner(u, env))
            return;
        const rows = await openTickets(env);
        return void await say(rows.length ? '🎫 Open tickets:\n' + rows.map(([n, x]) => `#${n} ${hEsc(shortName(x.from))}: ${hEsc(x.log.at(-1)[1].slice(0, 60))}`).join('\n') + '\n\nOpen /menu ← 💬 Support to answer.' : 'No open tickets.');
    }
    if (name === 'feedback' || name === 'ticket') {
        if (!f[name === 'ticket' ? 'tickets' : 'feedback'])
            return;
        if (group) {
            // remove the text from the group (it should stay private) and send the member to the private chat
            const un = await botName(env);
            if (name === 'feedback')
                await del();
            return void await plain(env, chat.id, `${mention(m.from)}, send /${name} to me in a private chat.`, { disable_notification: true, ...(un ? { reply_markup: { inline_keyboard: [[{ text: 'Open private chat', url: `https://t.me/${un}?start=${name}` }]] } } : {}) });
        }
        const text = c.c === 'start' ? '' : c.a.slice(0, 3000);
        if (!text)
            return void await say(name === 'ticket' ? '🎫 Describe your problem after the command:\n<code>/ticket my phone does not boot after flashing</code>' : '📮 Write your opinion after the command. Your name is not shown:\n<code>/feedback your message</code>');
        if (name === 'ticket')
            return void await openTicket(env, m, text);
        const owner = await ownerChat(env);
        if (!owner)
            return void await say('Feedback is not available yet.');
        if (!underLimit('fb:' + m.from.id, 3, 3600000))
            return void await say('Too many messages. Try again in an hour.');
        // only the text is passed on: no name, no ID, nothing is stored
        const r = await plain(env, owner, `📮 <b>Anonymous feedback</b>\n\n${hEsc(text)}`);
        return void await say(r.ok ? '✅ Sent. Your name was not included.' : '❌ Could not send it. Please try later.');
    }
    if (name === 'report') {
        if (!group || !f.report)
            return;
        const t = m.reply_to_message;
        if (!t || t.forum_topic_created)
            return void await say('ℹ️ Reply to the message you want to report with /report.');
        if (String(t.from?.id) === String(env.TG_TOKEN.split(':')[0]))
            return;
        const owner = await ownerChat(env);
        if (!owner)
            return;
        if (!underLimit('rp:' + m.from.id, 3, 600000))
            return void await del();
        const key = `rep:${chat.id}:${t.message_id}`;
        if (!await env.ZEST.get(key)) {
            const target = t.sender_chat ? null : t.from;
            await env.ZEST.put(key, JSON.stringify({ u: target && !target.is_bot ? target.id : 0 }), { expirationTtl: 7 * 86400 });
            const ar = (await getLang(env)) === 'ar', lines = ['🚩 <b>Report</b>', `💬 Group: ${hEsc(chat.title || chat.id)}`, `🙋 By: ${m.sender_chat ? 'anonymous admin' : mlUser(m.from)}`,
                `👤 Against: ${target ? mlUser(target) : hEsc(t.sender_chat?.title || 'a channel')}`, c.a && `📝 Reason: ${hEsc(c.a.slice(0, 200))}`,
                `✉️ Message: <i>${hEsc((t.text || t.caption || '[media message]').slice(0, 500))}</i>`, msgLink(chat.id, t.message_id)];
            const r = await plain(env, owner, (ar ? arPanel : x => x)(lines.filter(Boolean).join('\n')), { reply_markup: { inline_keyboard: [
                        [['🗑 Delete', 'd'], ['🔇 Mute 1h', 'm']], [['🚫 Ban', 'b'], ['✅ Ignore', 'i']]
                    ].map(row => row.map(([text, a]) => ({ text: ar ? arPanel(text) : text, callback_data: `rpt:${a}:${chat.id}:${t.message_id}` }))) } });
            if (!r.ok)
                return void await env.ZEST.delete(key);
        }
        await del();
        return void await plain(env, chat.id, '✅ Report sent to the admin.', { disable_notification: true });
    }
    if (name === 'away' || name === 'back') {
        if (m.sender_chat || m.from.is_bot || !await isChatAdmin(u, env, m))
            return;
        if (name === 'back') {
            await setAway(env, m.from, 0);
            return void await say('✅ Welcome back. Away replies are off.');
        }
        if (!f.away)
            return;
        const first = c.a.split(/\s+/)[0], sec = parseDur(first), a = await setAway(env, m.from, Math.min(sec || 86400, 90 * 86400), sec ? c.a.slice(first.length).trim() : c.a);
        return void await say(`💤 Away until ${when(a[m.from.id].until)} (Cairo). I will answer anyone who mentions or replies to you. /back ends it.`);
    }
}
