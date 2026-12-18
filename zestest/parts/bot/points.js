// Points, levels, /me, /info, streaks, karma
import { hEsc, isGroupChat } from './group-shared.js';
import { getWarns } from './guard.js';
import { WN_DEF, mention, modTarget } from './moderation-shared.js';
import { isChatAdmin } from './notes.js';
import { cairo, cfgGet } from './stats-shared.js';
import { tgCall } from './telegram.js';

// ---------- 6) points & activity (English): levels, /me, /info, daily streak, helper karma ----------
// Switches are in the bot menu (⭐ Points & activity). No extra KV writes: everything is stored with the all-time
// counter, at:<chat> u[id] = [messages, name, {k: helper points, d: last active day, s: streak, b: best streak}]
// Join / first-seen date is the value of mem:<chat>:<user>: "j<time>" or "f<time>" ("1" = before this feature).
export const PT_DEF = { levels: true, announce: true, streak: true, karma: true, me: true, info: true };
export const PT_ITEMS = [['levels', '🏅 Points & levels'], ['announce', '🎉 Level-up messages'], ['streak', '🔥 Daily streak'], ['karma', '🤝 Helper karma'], ['me', '🪪 /me card'], ['info', '🔎 /info for admins']];
export const LEVELS = [[0, 'Newcomer'], [100, 'Active'], [500, 'VIP']];
export const KARMA_PTS = 5, STREAK_GOAL = 7;
export const PT_CMDS = ['me', 'info'];
const ptScore = e => e[0] + KARMA_PTS * (e[2]?.k || 0) + (e[2]?.q || 0);
const levelOf = n => LEVELS.reduce((a, l, i) => n >= l[0] ? i : a, 0);
const dayBefore = date => { const d = new Date(date + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() - 1); return d.toISOString().slice(0, 10); };
export const shortName = f => (f.username ? '@' + f.username : [f.first_name, f.last_name].filter(Boolean).join(' ') || String(f.id)).slice(0, 28);
// "thanks" / "thank you" / "شكرا" / 👍 at the start of a short reply
const THANKS = /^(👍|thanks|thank you|thank u|thx|tysm|ty|شكرا)(?![\p{L}\p{N}])/iu;
const isThanks = m => { const x = String(m.text || m.sticker?.emoji || '').replace(/[ً-ٰٟـ]/g, '').trim(); return x.length <= 60 && THANKS.test(x); };
const KCD = new Map();
// who earns a helper point for this message? The same person can thank the same member once an hour.
export function karmaFor(m) {
    const to = m.reply_to_message;
    if (!to?.from || to.forum_topic_created || to.sender_chat || m.sender_chat || to.from.is_bot || to.from.id === 777000 || to.from.id === m.from.id || !isThanks(m))
        return null;
    const k = `${m.chat.id}:${m.from.id}:${to.from.id}`, now = Date.now();
    if (now - (KCD.get(k) || 0) < 3600000)
        return null;
    if (KCD.size > 5000)
        KCD.clear();
    KCD.set(k, now);
    return to.from;
}
// adds one batch of counted messages to the all-time record. Returns the members who reached a new level.
export function applyActivity(at, r, date) {
    const ids = new Set([r.u, r.k, r.q].flatMap(x => Object.keys(x || {}))), up = [];
    for (const id of ids) {
        const v = r.u?.[id], k = r.k?.[id], q = r.q?.[id];
        let e = at.u[id];
        const before = e ? levelOf(ptScore(e)) : 0;
        if (!e)
            e = at.u[id] = [0, (v || k || q)[1]];
        if (v) {
            e[0] += v[0];
            e[1] = v[1];
            const x = e[2] || (e[2] = {});
            if (v[0] && date && (!x.d || date > x.d)) {
                x.s = x.d === dayBefore(date) ? (x.s || 0) + 1 : 1;
                x.d = date;
                x.b = Math.max(x.b || 0, x.s);
            }
        }
        if (k) {
            const x = e[2] || (e[2] = {});
            x.k = (x.k || 0) + k[0];
        }
        if (q) {
            const x = e[2] || (e[2] = {});
            x.q = (x.q || 0) + q[0];
        }
        const after = levelOf(ptScore(e));
        if (after > before)
            up.push({ name: e[1], level: LEVELS[after][1], points: ptScore(e) });
    }
    return up;
}
export async function announceLevels(env, chat, up) {
    if (!up.length || !env.TG_TOKEN)
        return;
    const f = await cfgGet(env, 'bot:points', PT_DEF);
    if (!f.levels || !f.announce)
        return;
    for (const x of up.slice(0, 5))
        await tgCall(env, 'sendMessage', { chat_id: chat, text: `🎉 ${x.name} is now ${x.level}! (${x.points} points)`, disable_notification: true });
}
async function memberCard(env, chat, user, full) {
    await (await import('./stats.js')).flushStats(env);
    const f = await cfgGet(env, 'bot:points', PT_DEF), at = await env.ZEST.get('at:' + chat.id, 'json');
    const id = String(user.id), e = at?.u?.[id] || [0, '', {}], x = e[2] || {}, val = f.levels ? ptScore : v => v[0];
    const rows = Object.entries(at?.u || {}).filter(r => val(r[1])).sort((a, b) => val(b[1]) - val(a[1])), rank = rows.findIndex(r => r[0] === id);
    const w = await cfgGet(env, 'bot:warn', WN_DEF), warns = (await getWarns(env, `wn:${chat.id}:${id}`)).length;
    const mem = await env.ZEST.get(`mem:${chat.id}:${id}`) || '', ts = +mem.slice(1);
    const day = t => new Date(t).toLocaleDateString('en-GB', { timeZone: 'Africa/Cairo', dateStyle: 'medium' });
    const joined = mem[0] === 'j' && ts ? '📅 Joined: ' + day(ts) : mem[0] === 'f' && ts ? '📅 First seen: ' + day(ts) : '📅 Joined: before tracking started';
    const L = [`🪪 ${mention(user)}`];
    if (full)
        L.push(`🆔 <code>${id}</code>${user.username ? ' • @' + hEsc(user.username) : ''}`);
    L.push('');
    if (f.levels) {
        const pts = ptScore(e), i = levelOf(pts), next = LEVELS[i + 1];
        L.push(`🏅 Level: <b>${LEVELS[i][1]}</b> • ${pts} points` + (next ? ` (${next[0] - pts} to ${next[1]})` : ''));
    }
    L.push(rank < 0 ? '📊 Rank: not ranked yet' : `📊 Rank: #${rank + 1} of ${rows.length}`, `💬 Messages: ${e[0]}`);
    if (f.karma)
        L.push(`🤝 Helper points: ${x.k || 0}`);
    if (x.q)
        L.push(`🧠 Quiz points: ${x.q}`);
    if (f.streak) {
        const today = cairo().date, live = x.d === today || x.d === dayBefore(today) ? x.s || 0 : 0;
        L.push(`🔥 Streak: ${live} day${live === 1 ? '' : 's'}${live >= STREAK_GOAL ? ' ⭐' : ''} (best ${x.b || 0})`);
    }
    L.push(`⚠️ Warnings: ${warns}/${w.limit}`, joined);
    return L.join('\n');
}
const CARD_CD = new Map();
export async function pointsCommand(env, u, m, c) {
    const chat = m.chat;
    if (!isGroupChat(chat) || !env.TG_TOKEN || !m.from)
        return;
    const f = await cfgGet(env, 'bot:points', PT_DEF);
    if (!f[c.c])
        return;
    const say = text => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', disable_notification: true, link_preview_options: { is_disabled: true }, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } });
    if (c.c === 'me') {
        if (m.sender_chat || m.from.is_bot)
            return;
        const k = chat.id + ':' + m.from.id;
        if (Date.now() - (CARD_CD.get(k) || 0) < 20000)
            return; // 20 s cooldown per member
        if (CARD_CD.size > 5000)
            CARD_CD.clear();
        CARD_CD.set(k, Date.now());
        return void await say(await memberCard(env, chat, m.from, false));
    }
    if (!await isChatAdmin(u, env, m))
        return;
    const { user } = await modTarget(env, m, c);
    if (!user || user.is_bot)
        return void await say('ℹ️ Reply to the member\'s message with /info, or write their numeric ID after it.');
    const status = (await tgCall(env, 'getChatMember', { chat_id: chat.id, user_id: user.id })).result?.status;
    const extra = [status && `👥 Status: ${hEsc(status)}`, await env.ZEST.get(`trust:${chat.id}:${user.id}`) && '🤝 Trusted member'].filter(Boolean);
    await say([await memberCard(env, chat, user, true), ...extra].join('\n'));
}
