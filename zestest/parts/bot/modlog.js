// Admin log (moderation events)
import { hEsc, isGroupChat } from './group-shared.js';
import { ML_DEF, cfgGet } from './stats-shared.js';
import { tgCall } from './telegram.js';

// ---------- 3) admin log ----------
export const mlUser = x => `<a href="tg://user?id=${x.id}">${hEsc([x.first_name, x.last_name].filter(Boolean).join(' ').trim() || 'User')}</a>${x.username ? ' (@' + hEsc(x.username) + ')' : ''} <code>${x.id}</code>`;
export async function modLogSend(env, cat, e) {
    const c = await cfgGet(env, 'bot:modlog', ML_DEF);
    if (!c.on || !c.chat || !env.TG_TOKEN)
        return;
    if (c.cats?.[cat] === false)
        return;
    if (String(e.chat.id) === String(c.chat))
        return;
    const when = new Date().toLocaleString('en-GB', { timeZone: 'Africa/Cairo', dateStyle: 'medium', timeStyle: 'short' });
    const lines = [`${e.icon} <b>${e.title}</b>`, e.target && `👤 User: ${mlUser(e.target)}`, e.actor && `🛡 By: ${mlUser(e.actor)}`, `💬 Group: ${hEsc(e.chat.title || e.chat.id)}`, e.extra, `🕒 ${when} (Cairo)`].filter(Boolean);
    await tgCall(env, 'sendMessage', { chat_id: c.chat, text: lines.join('\n'), parse_mode: 'HTML', link_preview_options: { is_disabled: true }, disable_notification: true });
}
// bans, kicks, mutes, unmutes and admin changes made by anyone (the bot must be an admin of the group to receive them)
export async function modLogUpdate(u, env) {
    const cm = u.chat_member;
    if (!cm || !isGroupChat(cm.chat))
        return;
    const o = cm.old_chat_member, n = cm.new_chat_member, by = cm.from, user = n?.user;
    if (!o || !n || !user)
        return;
    if (String(by?.id) === String(env.TG_TOKEN || '').split(':')[0])
        return; // the bot's own actions are logged where they happen
    const chat = cm.chat, self = by?.id === user.id, e = { chat, target: user, actor: self ? null : by };
    const muted = x => x.status === 'restricted' && x.can_send_messages === false;
    const until = n.until_date && n.until_date > Date.now() / 1000 + 30 && n.until_date < Date.now() / 1000 + 366 * 86400 ? '⏳ Until: ' + new Date(n.until_date * 1000).toLocaleString('en-GB', { timeZone: 'Africa/Cairo', dateStyle: 'medium', timeStyle: 'short' }) : '⏳ Duration: until unmuted';
    if (n.status === 'kicked' && o.status !== 'kicked')
        return modLogSend(env, 'ban', { ...e, icon: '🚫', title: 'Member banned' });
    if (o.status === 'kicked' && n.status !== 'kicked')
        return modLogSend(env, 'ban', { ...e, icon: '♻️', title: 'Member unbanned' });
    if (n.status === 'left' && !['left', 'kicked'].includes(o.status) && !self)
        return modLogSend(env, 'ban', { ...e, icon: '👢', title: 'Member removed' });
    if (muted(n) && !muted(o))
        return modLogSend(env, 'mute', { ...e, icon: '🔇', title: 'Member muted', extra: until });
    if (muted(o) && !muted(n) && !['left', 'kicked'].includes(n.status))
        return modLogSend(env, 'mute', { ...e, icon: '🔊', title: 'Member unmuted' });
    if (n.status === 'restricted' && o.status !== 'restricted' && !muted(n))
        return modLogSend(env, 'mute', { ...e, icon: '⚠️', title: 'Member restricted (limited permissions)' });
    if (n.status === 'administrator' && o.status !== 'administrator')
        return modLogSend(env, 'admin', { ...e, icon: '⭐', title: 'Promoted to admin' });
    if (o.status === 'administrator' && !['administrator', 'creator', 'kicked', 'left'].includes(n.status))
        return modLogSend(env, 'admin', { ...e, icon: '🔻', title: 'Admin rights removed' });
}
