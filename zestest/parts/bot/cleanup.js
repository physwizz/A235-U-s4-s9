// Deleted-account cleanup
import { getWel, isGroupChat, lg } from './group-shared.js';
import { LANGS, t } from './lang.js';
import { modLogSend } from './modlog.js';
import { getLang, tgCall } from './telegram.js';

// ===== deleted-account cleanup =====
// Telegram bots cannot list a group's members, so the bot remembers the members it sees (messages, joins, chat_member
// updates) as mem:<chat>:<user> in KV. A cron tick (hourly) works through them in small batches (SCAN_BUDGET, default 40,
// because of the subrequest limit) and starts a new full pass every 24 hours. A member whose account is deleted
// (Telegram reports first_name "Deleted Account") is removed with ban + unban, so they could be re-added later.
// Needs: bot is admin with "Ban users", and the cron trigger in wrangler.jsonc. On/off in the bot menu (bot:clean).
const PG = ['🚫👻 تم طرد {n} حساب محذوف من الجروب', '🚫👻 {n} deleted accounts have been removed from this group', '🚫👻 {n} akun terhapus dikeluarkan dari grup ini', '🚫👻 {n} حساب حذف‌شده از این گروه بیرون انداخته شد', '🚫👻 {n} gelöschte Konten wurden aus dieser Gruppe entfernt', '🚫👻 Đã xóa {n} tài khoản đã xóa khỏi nhóm này', '🚫👻 इस ग्रुप से {n} डिलीट अकाउंट हटाए गए', '🚫👻 Se expulsaron {n} cuentas eliminadas de este grupo', '🚫👻 {n} contas excluídas foram removidas deste grupo', '🚫👻 已从本群移除 {n} 个已注销账号'];
export const getClean = async (env) => ({ on: true, removed: 0, ...(await env.ZEST.get('bot:clean', 'json') || {}) });
const SEEN = new Set();
export async function trackUpdate(u, env) {
    const forget = (chat, id) => { SEEN.delete(`mem:${chat}:${id}`); return env.ZEST.delete(`mem:${chat}:${id}`); };
    const add = async (chat, user, joined) => {
        if (!chat || !isGroupChat(chat) || !user || user.is_bot || user.id === 777000 || user.first_name === 'Deleted Account')
            return;
        const k = `mem:${chat.id}:${user.id}`, g = 'grp:' + chat.id;
        if (SEEN.size > 5000)
            SEEN.clear();
        if (!SEEN.has(g)) {
            SEEN.add(g);
            if (!await env.ZEST.get(g))
                await env.ZEST.put(g, (chat.title || '').slice(0, 80) || '1');
        }
        if (user.id === 0 || (!joined && SEEN.has(k)))
            return;
        SEEN.add(k);
        const old = await env.ZEST.get(k), now = Date.now();
        if (joined) {
            if (!(old?.[0] === 'j' && now - +old.slice(1) < 60000))
                await env.ZEST.put(k, 'j' + now);
        }
        else if (!old)
            await env.ZEST.put(k, 'f' + now);
    };
    const m = u.message;
    if (m && isGroupChat(m.chat)) {
        if (m.left_chat_member) {
            if (!m.left_chat_member.is_bot)
                await forget(m.chat.id, m.left_chat_member.id);
            return;
        }
        for (const x of m.new_chat_members || [])
            await add(m.chat, x, true);
        await add(m.chat, m.from);
        if (m.reply_to_message?.from)
            await add(m.chat, m.reply_to_message.from);
    }
    const cm = u.chat_member;
    if (cm && isGroupChat(cm.chat)) {
        const n = cm.new_chat_member;
        if (['left', 'kicked'].includes(n?.status))
            await forget(cm.chat.id, n.user.id);
        else if (n)
            await add(cm.chat, n.user, ['left', 'kicked'].includes(cm.old_chat_member?.status));
    }
    const my = u.my_chat_member;
    if (my && isGroupChat(my.chat)) {
        if (['left', 'kicked'].includes(my.new_chat_member?.status))
            await env.ZEST.delete('grp:' + my.chat.id);
        else
            await add(my.chat, { id: 0, first_name: '-' }); // registers the group
    }
}
// one batch of members of one group
async function cleanBatch(env, chat, st, budget) {
    const prefix = `mem:${chat}:`;
    const r = await env.ZEST.list({ prefix, limit: budget, cursor: st.cursor || undefined });
    let checked = 0, removed = 0;
    for (const k of r.keys) {
        const uid = +k.name.slice(prefix.length);
        const res = await tgCall(env, 'getChatMember', { chat_id: +chat, user_id: uid });
        if (!res.ok) {
            if (res.error_code === 429)
                return { checked, removed, stop: 'rate' };
            if (/chat not found|bot was kicked|bot is not a member|CHAT_ADMIN_REQUIRED/i.test(res.description || ''))
                return { checked, removed, stop: 'access' };
            if (/user not found|PARTICIPANT_ID_INVALID/i.test(res.description || ''))
                await env.ZEST.delete(k.name);
            continue;
        }
        checked++;
        const mem = res.result, us = mem.user || {};
        if (['left', 'kicked'].includes(mem.status)) {
            await env.ZEST.delete(k.name);
            continue;
        }
        if (us.first_name === 'Deleted Account' && !us.is_bot && !['creator', 'administrator'].includes(mem.status)) {
            const b = await tgCall(env, 'banChatMember', { chat_id: +chat, user_id: uid, revoke_messages: false });
            if (!b.ok)
                return { checked, removed, stop: 'rights' };
            await tgCall(env, 'unbanChatMember', { chat_id: +chat, user_id: uid, only_if_banned: true });
            await env.ZEST.delete(k.name);
            removed++;
        }
    }
    return { checked, removed, done: r.list_complete, cursor: r.list_complete ? null : r.cursor };
}
// one cron tick (or "scan now"): continue passes in progress, start new ones that are due
export async function scanTick(env, force, botLang) {
    const out = { checked: 0, removed: 0, groups: 0 };
    const cfg = await getClean(env);
    if (!cfg.on || !env.TG_TOKEN)
        return out;
    const wl = lg((await getWel(env)).lang), now = Date.now(), DAY = 86400000;
    let left = Math.max(5, Math.min(+env.SCAN_BUDGET || 40, 900));
    for (const g of (await env.ZEST.list({ prefix: 'grp:' })).keys) {
        if (left <= 0)
            break;
        const chat = g.name.slice(4), sk = 'scan:' + chat;
        let st = await env.ZEST.get(sk, 'json') || { next: 0 };
        if (!st.active) {
            if (!force && now < (st.next || 0))
                continue;
            st = { active: true, cursor: null, checked: 0, removed: 0, start: now };
        }
        out.groups++;
        const b = await cleanBatch(env, chat, st, left);
        left -= b.checked + b.removed * 2 + 1;
        st.checked += b.checked;
        st.removed += b.removed;
        out.checked += b.checked;
        out.removed += b.removed;
        if (b.stop === 'rate') {
            await env.ZEST.put(sk, JSON.stringify(st));
            break;
        }
        if (b.stop || b.done) {
            if (b.stop === 'rights') {
                const owner = await env.ZEST.get('tg:chat');
                if (owner)
                    await tgCall(env, 'sendMessage', { chat_id: owner, text: t(botLang || await getLang(env), 'clean_rights', { t: (await env.ZEST.get(g.name)) || chat }) });
            }
            if (b.stop === 'access')
                await env.ZEST.delete(g.name);
            if (st.removed > 0) {
                await modLogSend(env, 'ban', { icon: '🧹', title: `Cleaner removed ${st.removed} deleted account${st.removed === 1 ? '' : 's'}`, chat: { id: +chat, title: (await env.ZEST.get(g.name)) || chat } }).catch(() => { });
                const last = await env.ZEST.get('purge:' + chat);
                if (last)
                    await tgCall(env, 'deleteMessage', { chat_id: +chat, message_id: +last });
                const r = await tgCall(env, 'sendMessage', { chat_id: +chat, text: PG[LANGS.indexOf(wl)].replace('{n}', st.removed), disable_notification: true });
                if (r.ok)
                    await env.ZEST.put('purge:' + chat, String(r.result.message_id), { expirationTtl: 604800 });
            }
            st = { active: false, next: st.start + DAY };
        }
        else
            st.cursor = b.cursor;
        await env.ZEST.put(sk, JSON.stringify(st));
    }
    if (out.removed)
        await env.ZEST.put('bot:clean', JSON.stringify({ ...cfg, removed: (cfg.removed || 0) + out.removed }));
    return out;
}
