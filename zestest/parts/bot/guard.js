// Protection: anti-flood, raid lock, link check, trusted members
import { hEsc, isGroupChat } from './group-shared.js';
import { NO_PERMS, WN_DEF, durText, mention, modTarget } from './moderation-shared.js';
import { mlUser, modLogSend } from './modlog.js';
import { isChatAdmin } from './notes.js';
import { cfgGet, cfgSet } from './stats-shared.js';
import { isOwner, tgCall } from './telegram.js';

// ---------- 5) protection (English): anti-flood, raid lock, tidy, link check, trusted members, new member check ----------
// Switches are in the bot menu (🛡 Protection). The bot must be a group admin with "Delete messages" and "Ban users".
// KV: bot:guard (switches)  bot:badlinks (your blocked domains)  trust:<chat>:<user>  raid:<chat> (lock, expires)
//     wn:<chat>:<user> (warning times)  wnbak:<chat>:<user> (last copy before a removal, kept 30 days)
// Flood and join counters live in memory, so they are approximate when Cloudflare runs more than one copy of the Worker.
export const GD_DEF = { flood: false, raid: false, tidy: false, links: false, newbie: false, expiry: true };
export const GD_ITEMS = [['flood', '🌊 Anti-flood'], ['raid', '🚨 Raid lock'], ['tidy', '🧽 Delete join/leave/pin notices'], ['links', '🔗 Link check'], ['newbie', '🔍 New member check'], ['expiry', '⌛ Warnings expire (30 days)']];
export const FLOOD = { max: 5, secs: 10, mute: 600 };
export const RAID = { max: 15, secs: 120, lock: 900 };
const WARN_TTL = 30 * 86400000;
const BAD_LINKS = ['grabify.link', 'iplogger.org', 'iplogger.com', 'iplogger.ru', '2no.co', 'yip.su', 'iplis.ru', 'blasze.com'];
export const GUARD_CMDS = ['trust', 'untrust', 'trusted', 'restorewarns', 'unlock', 'blocklink', 'unblocklink', 'blocklist'];
export const GUARD_MENU = [['trust', 'Trust a member (reply)'], ['untrust', 'Remove trust (reply)'], ['trusted', 'List trusted members'], ['restorewarns', 'Restore removed warnings (reply)'], ['unlock', 'End a raid lock']].map(([command, description]) => ({ command, description }));
// warnings are stored as a list of times; an old plain number is converted the first time it is read
export async function getWarns(env, key) {
    const raw = await env.ZEST.get(key);
    if (!raw)
        return [];
    let a;
    try {
        a = JSON.parse(raw);
    }
    catch {
        return [];
    }
    if (typeof a === 'number') {
        a = Array(Math.max(0, Math.min(a, 100))).fill(Date.now());
        await env.ZEST.put(key, JSON.stringify(a));
    }
    if (!Array.isArray(a))
        return [];
    const g = await cfgGet(env, 'bot:guard', GD_DEF);
    return g.expiry ? a.filter(x => Date.now() - x < WARN_TTL) : a;
}
export const saveWarns = (env, key, a) => a.length ? env.ZEST.put(key, JSON.stringify(a)) : env.ZEST.delete(key);
const bakKey = key => key.replace(/^wn:/, 'wnbak:');
export const bakWarns = async (env, key, a) => { if (a.length)
    await env.ZEST.put(bakKey(key), JSON.stringify(a), { expirationTtl: 30 * 86400 }); };
// admins, the owner and trusted members are never punished. If Telegram cannot tell us who the admins are, do nothing.
const ADM = new Map();
export async function isProtected(env, chat, user) {
    if (env.TG_OWNER && String(user.id) === String(env.TG_OWNER).trim())
        return true;
    if (await env.ZEST.get(`trust:${chat}:${user.id}`))
        return true;
    let a = ADM.get(chat);
    if (!a || Date.now() - a.t > 300000) {
        const r = await tgCall(env, 'getChatAdministrators', { chat_id: chat });
        if (!r.ok)
            return true;
        a = { t: Date.now(), ids: new Set(r.result.map(x => x.user.id)) };
        ADM.set(chat, a);
    }
    return a.ids.has(user.id);
}
const hostOf = s => { try {
    return new URL(/^[a-z][a-z0-9+.-]*:\/\//i.test(s) ? s : 'http://' + s).hostname.toLowerCase().replace(/\.+$/, '').replace(/^www\./, '');
}
catch {
    return '';
} };
function linksIn(m) {
    const out = [];
    for (const [text, ents] of [[m.text, m.entities], [m.caption, m.caption_entities]])
        for (const e of ents || []) {
            if (e.type === 'url')
                out.push(String(text || '').slice(e.offset, e.offset + e.length));
            else if (e.type === 'text_link')
                out.push(e.url);
        }
    return out.map(hostOf).filter(Boolean);
}
const badHost = (h, list) => list.some(d => h === d || h.endsWith('.' + d));
const FL = new Map();
function floodHit(m) {
    const k = m.chat.id + ':' + m.from.id, now = m.date || Math.floor(Date.now() / 1000);
    if (FL.size > 5000)
        FL.clear();
    const a = (FL.get(k) || []).filter(x => now - x.t < FLOOD.secs);
    if (!(m.media_group_id && a.some(x => x.g === m.media_group_id)))
        a.push({ t: now, g: m.media_group_id }); // an album counts once
    if (a.length > FLOOD.max) {
        FL.delete(k);
        return true;
    }
    FL.set(k, a);
    return false;
}
export const groupSay = (env, chat, text) => tgCall(env, 'sendMessage', { chat_id: chat, text, parse_mode: 'HTML', disable_notification: true, link_preview_options: { is_disabled: true } });
export async function ownerSay(env, text) {
    const owner = await env.ZEST.get('tg:chat');
    if (owner)
        await tgCall(env, 'sendMessage', { chat_id: owner, text, parse_mode: 'HTML', link_preview_options: { is_disabled: true } });
}
// every group message (and edit). true = the message was blocked, so nothing else should handle it
export async function guardMessage(m, env, edited) {
    if (!env.TG_TOKEN || !isGroupChat(m.chat))
        return false;
    const g = await cfgGet(env, 'bot:guard', GD_DEF), chat = m.chat.id;
    const del = () => tgCall(env, 'deleteMessage', { chat_id: chat, message_id: m.message_id });
    if (m.new_chat_members || m.left_chat_member || m.pinned_message) {
        if (g.tidy && !edited)
            await del();
        return false;
    }
    const f = m.from;
    if (!f || m.sender_chat || m.is_automatic_forward || f.is_bot || f.id === 777000)
        return false;
    if (g.links) {
        const hosts = linksIn(m);
        if (hosts.length) {
            const list = [...BAD_LINKS, ...(await cfgGet(env, 'bot:badlinks', { list: [] })).list];
            const hit = hosts.find(h => badHost(h, list));
            if (hit && !await isProtected(env, chat, f)) {
                if ((await del()).ok) {
                    await groupSay(env, chat, `🔗 ${mention(f)}, your message was removed: it contained a blocked link.`);
                    await modLogSend(env, 'del', { icon: '🔗', title: 'Blocked link removed', chat: m.chat, target: f, extra: '🌐 Domain: <code>' + hEsc(hit) + '</code>' });
                    return true;
                }
            }
        }
    }
    if (g.flood && !edited && floodHit(m) && !await isProtected(env, chat, f)) {
        const r = await tgCall(env, 'restrictChatMember', { chat_id: chat, user_id: f.id, permissions: NO_PERMS, until_date: Math.floor(Date.now() / 1000) + FLOOD.mute });
        if (r.ok) {
            await groupSay(env, chat, `🌊 ${mention(f)} was muted for ${durText(FLOOD.mute)}: too many messages.`);
            await modLogSend(env, 'mute', { icon: '🌊', title: 'Muted for flooding', chat: m.chat, target: f, extra: '⏳ Duration: ' + durText(FLOOD.mute) });
            return true;
        }
    }
    return false;
}
const JOINS = new Map(), RLOCK = new Map();
export const raidLocked = async (env, chat) => Date.now() < (RLOCK.get(chat) || 0) || !!await env.ZEST.get('raid:' + chat);
// joins arrive as chat_member updates (the bot must be a group admin to receive them)
export async function guardJoin(u, env) {
    const cm = u.chat_member;
    if (!cm || !env.TG_TOKEN || !isGroupChat(cm.chat))
        return;
    const o = cm.old_chat_member, n = cm.new_chat_member, user = n?.user;
    const out = x => ['left', 'kicked'].includes(x?.status) || (x?.status === 'restricted' && x.is_member === false);
    const inside = x => x?.status === 'member' || (x?.status === 'restricted' && x.is_member !== false);
    if (!user || user.is_bot || !out(o) || !inside(n))
        return;
    if (cm.from?.id !== user.id)
        return; // added or approved by someone else
    const g = await cfgGet(env, 'bot:guard', GD_DEF), chat = cm.chat.id, now = Date.now();
    if (g.raid) {
        // ban + unban removes the account but lets it join again later
        const kick = async () => {
            const r = await tgCall(env, 'banChatMember', { chat_id: chat, user_id: user.id });
            if (r.ok)
                await tgCall(env, 'unbanChatMember', { chat_id: chat, user_id: user.id, only_if_banned: true });
        };
        if (await raidLocked(env, chat))
            return kick();
        const a = (JOINS.get(chat) || []).filter(x => now - x < RAID.secs * 1000);
        a.push(now);
        JOINS.set(chat, a);
        if (a.length > RAID.max) {
            JOINS.delete(chat);
            RLOCK.set(chat, now + 60000);
            await env.ZEST.put('raid:' + chat, String(now), { expirationTtl: RAID.lock });
            await kick();
            const mins = RAID.lock / 60;
            await groupSay(env, chat, `🚨 Too many joins at once. New joins are paused for ${mins} minutes.`);
            await ownerSay(env, `🚨 <b>Raid lock</b> in ${hEsc(cm.chat.title || chat)}\nMore than ${RAID.max} joins in ${RAID.secs / 60} minutes. New joiners are removed for ${mins} minutes.\nSend /unlock in the group to end it now.`);
            return;
        }
    }
    if (g.newbie && !user.username) {
        // Telegram does not tell bots how old an account is: we can only check the username and the photo
        const p = await tgCall(env, 'getUserProfilePhotos', { user_id: user.id, limit: 1 });
        if (p.ok && p.result.total_count === 0)
            await ownerSay(env, `🔍 <b>Check this new member</b>\n👤 ${mlUser(user)}\n💬 Group: ${hEsc(cm.chat.title || chat)}\nNo username and no visible profile photo.`);
    }
}
export async function guardCommand(env, u, m, c) {
    const chat = m.chat;
    const say = text => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', link_preview_options: { is_disabled: true }, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } });
    if (['blocklink', 'unblocklink', 'blocklist'].includes(c.c)) { // owner only, private chat
        if (!await isOwner(u, env))
            return;
        const cur = (await env.ZEST.get('bot:badlinks', 'json'))?.list || [];
        if (c.c === 'blocklist')
            return void await say(`🔗 Built-in blocked domains: ${BAD_LINKS.length}\nYours (${cur.length}):\n${cur.map(hEsc).join('\n') || 'none'}`);
        const d = hostOf(c.a.split(/\s+/)[0]);
        if (!d.includes('.'))
            return void await say(`ℹ️ Example: <code>/${c.c} bad-site.com</code>`);
        const next = cur.filter(x => x !== d);
        if (c.c === 'blocklink') {
            if (next.length >= 500)
                return void await say('❌ The list is full (500).');
            next.push(d);
        }
        else if (next.length === cur.length)
            return void await say('ℹ️ That domain is not in your list.');
        await cfgSet(env, 'bot:badlinks', { list: next });
        return void await say((c.c === 'blocklink' ? '⛔ Blocked: ' : '✅ Unblocked: ') + hEsc(d));
    }
    if (!isGroupChat(chat) || !await isChatAdmin(u, env, m))
        return;
    if (c.c === 'unlock') {
        RLOCK.delete(chat.id);
        JOINS.delete(chat.id);
        await env.ZEST.delete('raid:' + chat.id);
        return void await say('🔓 Raid lock ended. New members can join (allow up to a minute).');
    }
    if (c.c === 'trusted') {
        const prefix = `trust:${chat.id}:`, keys = (await env.ZEST.list({ prefix, limit: 50 })).keys;
        const rows = await Promise.all(keys.map(async (k) => `• ${hEsc(await env.ZEST.get(k.name))} <code>${k.name.slice(prefix.length)}</code>`));
        return void await say(rows.length ? '🤝 Trusted members:\n' + rows.join('\n') : 'No trusted members yet. Reply to a message with /trust.');
    }
    const { user } = await modTarget(env, m, c);
    if (!user || user.is_bot)
        return void await say(`ℹ️ Reply to the member's message with /${c.c}, or write their numeric ID after it.`);
    if (c.c === 'trust') {
        await env.ZEST.put(`trust:${chat.id}:${user.id}`, ([user.first_name, user.last_name].filter(Boolean).join(' ') || String(user.id)).slice(0, 60));
        return void await say(`🤝 ${mention(user)} is now trusted: no link check, no anti-flood, no warnings.`);
    }
    if (c.c === 'untrust') {
        await env.ZEST.delete(`trust:${chat.id}:${user.id}`);
        return void await say(`✅ ${mention(user)} is no longer trusted.`);
    }
    if (c.c === 'restorewarns') {
        const key = `wn:${chat.id}:${user.id}`, old = await env.ZEST.get(bakKey(key), 'json');
        if (!old?.length)
            return void await say(`ℹ️ No saved copy of warnings for ${mention(user)}.`);
        const all = [...old, ...(await getWarns(env, key)).filter(x => !old.includes(x))];
        await saveWarns(env, key, all);
        const n = (await getWarns(env, key)).length, w = await cfgGet(env, 'bot:warn', WN_DEF);
        await modLogSend(env, 'warn', { icon: '⏪', title: 'Warnings restored', chat, target: user, actor: m.sender_chat ? null : m.from, extra: `Now: ${n}/${w.limit}` });
        return void await say(`⏪ Warnings restored for ${mention(user)}: ${n}/${w.limit}.\nThis does not unban or unmute.`);
    }
}
