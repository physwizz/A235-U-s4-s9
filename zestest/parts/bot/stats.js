// Weekly leaderboard + message counting
import { FN_DEF, flushReacts, quizTopLines, reactLines } from './games.js';
import { botName, isGroupChat } from './group-shared.js';
import { PT_DEF, announceLevels, applyActivity, karmaFor, shortName } from './points.js';
import { tgCall } from './telegram.js';
import { sleep, WK_DEF, cfgGet, cfgSet, cairo, dayStr, statBuf, armStatTimer, takeStatBuf, dayRecs, sumRecs, medals, BOARD_CD } from './stats-shared.js';

// ===== Project Zest extras: weekly leaderboard, auto release posts, admin log =====
// Everything here is English only and is switched on/off from the bot menu (private chat).
// KV: bot:weekly  bot:auto  bot:modlog (settings)   st:<chat>:<YYYY-MM-DD> (daily group stats, kept 28 days)   bot:origin
// ---------- 1) weekly leaderboard ----------
// Group messages are counted in memory and saved to KV in one write every ~20 s (not one write per message).
export async function countUpdate(u, env, ctx) {
    const m = u.message;
    if (!m || !isGroupChat(m.chat))
        return;
    const pf = await cfgGet(env, 'bot:points', PT_DEF), fun = await cfgGet(env, 'bot:fun', FN_DEF);
    if (!(await cfgGet(env, 'bot:weekly', WK_DEF)).on && !Object.values(pf).some(Boolean) && !fun.mow && !fun.gift)
        return;
    const c = cairo(), key = `st:${m.chat.id}:${c.date}`;
    const r = statBuf(key);
    const people = (m.new_chat_members || []).filter(x => !x.is_bot);
    if (people.length)
        r.j += people.length;
    if (m.left_chat_member && !m.left_chat_member.is_bot)
        r.l++;
    const real = m.text || m.caption || m.photo || m.video || m.document || m.sticker || m.voice || m.audio || m.animation || m.video_note || m.poll;
    const f = m.from;
    let thanked = null;
    if (real && f && !f.is_bot && f.id !== 777000) {
        r.m++;
        r.h[c.hour]++;
        const id = String(f.id), nm = (f.username ? '@' + f.username : [f.first_name, f.last_name].filter(Boolean).join(' ') || id).slice(0, 28);
        const e = r.u[id] || (Object.keys(r.u).length < 1500 ? (r.u[id] = [0, nm]) : null);
        if (e) {
            e[0]++;
            e[1] = nm;
        }
        thanked = pf.karma ? karmaFor(m) : null;
        if (thanked) {
            const k = r.k || (r.k = {}), t = String(thanked.id);
            k[t] = [(k[t]?.[0] || 0) + 1, shortName(thanked)];
        }
    }
    if (armStatTimer()) {
        ctx.waitUntil(sleep(20000).then(() => flushStats(env)).catch(() => { }));
    }
    // a quiet 👏 on the "thanks" message shows that the point was counted
    if (thanked)
        await tgCall(env, 'setMessageReaction', { chat_id: m.chat.id, message_id: m.message_id, reaction: [{ type: 'emoji', emoji: '👏' }] });
}
export async function flushStats(env) {
    const items = takeStatBuf();
    await flushReacts(env).catch(() => { });
    for (const [key, r] of items) {
        const [, chat, date] = key.split(':');
        await addAllTime(env, chat, r, date).then(up => announceLevels(env, chat, up)).catch(() => { });
        delete r.k;
        delete r.q;
        const old = await env.ZEST.get(key, 'json');
        if (old) {
            r.m += old.m || 0;
            r.j += old.j || 0;
            r.l += old.l || 0;
            (old.h || []).forEach((n, i) => r.h[i] = (r.h[i] || 0) + n);
            for (const [id, v] of Object.entries(old.u || {})) {
                const e = r.u[id];
                if (e)
                    e[0] += v[0];
                else
                    r.u[id] = v;
            }
        }
        await env.ZEST.put(key, JSON.stringify(r), { expirationTtl: 28 * 86400 });
    }
}
// all-time counter: at:<chat> = {m:total messages, since:date, u:{id:[count,name]}} (no expiry, top 2000 members kept)
async function addAllTime(env, chat, r, date) {
    const k = 'at:' + chat;
    let at = await env.ZEST.get(k, 'json');
    if (!at) {
        // first time: start from the daily stats that already exist (up to 28 days back)
        const days = [];
        for (let i = 27; i >= 0; i--)
            days.push(dayStr(i));
        const recs = await Promise.all(days.map(d => env.ZEST.get(`st:${chat}:${d}`, 'json')));
        const s = sumRecs(recs.filter(Boolean)), f = recs.findIndex(Boolean);
        at = { m: s.m, since: f < 0 ? cairo().date : days[f], u: s.u };
    }
    at.m += r.m || 0;
    const up = applyActivity(at, r, date);
    const ids = Object.keys(at.u);
    if (ids.length > 2000) {
        const keep = ids.sort((a, b) => at.u[b][0] - at.u[a][0]).slice(0, 2000), u = {};
        keep.forEach(x => u[x] = at.u[x]);
        at.u = u;
    }
    await env.ZEST.put(k, JSON.stringify(at));
    return up;
}
const rankLines = (rows, n) => rows.slice(0, n).map(([id, [c, nm]], i) => `${medals[i] || (i + 1) + '.'} ${nm} — ${c}`);
const rankLine = (rows, viewer, what) => {
    const i = rows.findIndex(r => r[0] === String(viewer));
    return i < 0 ? `📍 You have no messages ${what} yet.` : `📍 Your rank: #${i + 1} of ${rows.length} — ${rows[i][1][0]} messages`;
};
async function weeklyText(env, chat, title, viewer) {
    const [cur, prev] = await Promise.all([dayRecs(env, chat, 0, 7), dayRecs(env, chat, 7, 7)]);
    const a = sumRecs(cur), b = sumRecs(prev);
    const rows = Object.entries(a.u).sort((x, y) => y[1][0] - x[1][0]);
    const peak = a.h.indexOf(Math.max(...a.h));
    const trend = b.m ? (a.m >= b.m ? '▲ ' : '▼ ') + Math.abs(Math.round((a.m - b.m) / b.m * 100)) + '% vs last week' : '';
    const L = [`📈 Weekly leaderboard — ${title}`, `${dayStr(6)} → ${dayStr(0)}`, '',
        `💬 Messages: ${a.m.toLocaleString('en-US')}${trend ? ' (' + trend + ')' : ''}`,
        `👥 Active members: ${rows.length}`,
        `➕ Joined: ${a.j}    ➖ Left: ${a.l}`];
    if (a.m)
        L.push(`⏰ Busiest hour: ${String(peak).padStart(2, '0')}:00 (Cairo)`);
    L.push('');
    if (!rows.length)
        L.push('No messages counted yet. Counting starts from the moment this feature is on and the bot is in the group.');
    else {
        L.push('🏆 Most active members this week', ...rankLines(rows, 10));
    }
    const rx = await reactLines(env, chat);
    if (rx.length)
        L.push('', '❤️ Most reacted messages this week', ...rx);
    if (viewer)
        L.push('', rankLine(rows, viewer, 'this week'));
    return L.join('\n');
}
async function allTimeText(env, chat, title, viewer, n = 10) {
    const at = await env.ZEST.get('at:' + chat, 'json');
    const L = [`🏆 All-time leaderboard — ${title}`];
    const rows = Object.entries(at?.u || {}).filter(x => x[1][0]).sort((x, y) => y[1][0] - x[1][0]);
    if (!rows.length)
        return L.concat(['', 'No messages counted yet.']).join('\n');
    L.push(`Since ${at.since} • ${at.m.toLocaleString('en-US')} messages • ${rows.length} members`, '', ...rankLines(rows, n));
    const qz = quizTopLines(at, 5);
    if (qz.length)
        L.push('', '🧠 Quiz points', ...qz);
    if (viewer)
        L.push('', rankLine(rows, viewer, 'counted'));
    return L.join('\n');
}
const groupTitle = async (env, g) => { const t = await env.ZEST.get(g.name); return !t || t === '1' ? 'Group' : t; };
export async function weeklyAll(env, withAll) {
    const gl = (await env.ZEST.list({ prefix: 'grp:' })).keys, out = [];
    for (const g of gl) {
        const t = await groupTitle(env, g), id = g.name.slice(4);
        out.push(await weeklyText(env, id, t) + (withAll ? '\n\n' + await allTimeText(env, id, t, 0, 5) : ''));
    }
    return out.length ? out : ['The bot is not in any group yet. Add it to your group and make it an admin.'];
}
export async function allTimeAll(env) {
    const gl = (await env.ZEST.list({ prefix: 'grp:' })).keys, out = [];
    for (const g of gl)
        out.push(await allTimeText(env, g.name.slice(4), await groupTitle(env, g), 0, 15));
    return out.length ? out : ['The bot is not in any group yet. Add it to your group and make it an admin.'];
}
// /top, /leaderboard (this week) and /alltop in a group: any member can use them
export async function boardCommand(env, m, c) {
    const chat = m.chat;
    if (!isGroupChat(chat) || !env.TG_TOKEN || !m.from || m.sender_chat)
        return;
    const uname = (await botName(env)).toLowerCase();
    if (c.bot && uname && c.bot.toLowerCase() !== uname)
        return;
    const w = await cfgGet(env, 'bot:weekly', WK_DEF);
    if (!w.on || !w.pub)
        return;
    const ck = chat.id + ':' + c.c;
    if (Date.now() - (BOARD_CD.get(ck) || 0) < 20000)
        return; // 20 s cooldown per group, stops spam
    BOARD_CD.set(ck, Date.now());
    await flushStats(env);
    const title = chat.title || 'Group', text = c.c === 'alltop' ? await allTimeText(env, chat.id, title, m.from.id) : await weeklyText(env, chat.id, title, m.from.id);
    await tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true }, link_preview_options: { is_disabled: true } });
}
// cron (every hour): on the chosen day, from 20:00 Cairo, send the leaderboard to the owner's private chat only
export async function weeklyTick(env) {
    if (!env.TG_TOKEN)
        return;
    const w = await cfgGet(env, 'bot:weekly', WK_DEF);
    if (!w.on)
        return;
    const c = cairo();
    if (c.wd !== w.day || c.hour < 20 || w.last === c.date)
        return;
    const owner = await env.ZEST.get('tg:chat');
    if (!owner)
        return;
    await cfgSet(env, 'bot:weekly', { ...w, last: c.date });
    for (const txt of await weeklyAll(env, true))
        await tgCall(env, 'sendMessage', { chat_id: owner, text: txt.slice(0, 4096) });
}
