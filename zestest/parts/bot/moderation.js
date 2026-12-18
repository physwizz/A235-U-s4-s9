// /warn /mute /ban and friends
import { botName, getRules, hEsc, isGroupChat } from './group-shared.js';
import { bakWarns, getWarns, saveWarns } from './guard.js';
import { modLogSend } from './modlog.js';
import { isChatAdmin } from './notes.js';
import { cfgGet } from './stats-shared.js';
import { tgCall } from './telegram.js';
import { WN_DEF, durText, parseDur, parseRuleArg, ruleText, NO_PERMS, ALL_PERMS, mention, modTarget } from './moderation-shared.js';
export { WN_DEF, durText, parseDur, NO_PERMS, ALL_PERMS, mention, modTarget } from './moderation-shared.js';

// ---------- 4) moderation commands: /warn /unwarn /warns /resetwarns /mute /unmute /ban /unban ----------
// Group admins only. Reply to the member's message (or give a numeric ID). KV: bot:warn (settings), wn:<chat>:<user> (warning count)
export const MOD_CMDS = ['warn', 'unwarn', 'warns', 'resetwarns', 'mute', 'unmute', 'ban', 'unban'];
export const MOD_MENU = [['warn', 'Warn a member: /warn 3 (rule number)'], ['unwarn', 'Remove one warning'], ['warns', 'Show warnings'], ['resetwarns', 'Clear all warnings'], ['mute', 'Mute a member: /mute 1h reason'], ['unmute', 'Unmute a member'], ['ban', 'Ban a member'], ['unban', 'Unban a member']].map(([command, description]) => ({ command, description }));
export const WN_MINS = [15, 60, 360, 1440, 10080];
export async function modCommand(env, u, m, c) {
    const chat = m.chat;
    if (!isGroupChat(chat) || !env.TG_TOKEN)
        return;
    const uname = (await botName(env)).toLowerCase();
    if (c.bot && uname && c.bot.toLowerCase() !== uname)
        return;
    const say = (text, extra) => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', link_preview_options: { is_disabled: true }, ...extra });
    const isAdm = await isChatAdmin(u, env, m);
    const t = await modTarget(env, m, c), user = t.user;
    const actor = m.sender_chat ? null : m.from;
    // anyone can look at their own warnings
    if (c.c === 'warns' && (!isAdm || !user)) {
        const me = m.from;
        if (!me || m.sender_chat)
            return;
        const w = await cfgGet(env, 'bot:warn', WN_DEF), n = (await getWarns(env, `wn:${chat.id}:${me.id}`)).length;
        return void await say(`📋 ${mention(me)}, you have ${n}/${w.limit} warning${n === 1 ? '' : 's'}.`);
    }
    if (!isAdm)
        return; // everything else: admins only, silently ignored for members
    const del = () => tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: m.message_id });
    if (!user)
        return void await say('ℹ️ Reply to the member\'s message with the command, or write their numeric ID after it.\nExamples: /warn 3 (rule number) • /warn spam • /mute 2h • /ban');
    if (user.is_bot || String(user.id) === String(env.TG_TOKEN.split(':')[0]))
        return void await say('❌ I do not act on bots.');
    const reasonOf = txt => txt.trim().slice(0, 200);
    const warnKey = `wn:${chat.id}:${user.id}`, w = await cfgGet(env, 'bot:warn', WN_DEF);
    const getList = () => getWarns(env, warnKey), getN = async () => (await getList()).length;
    const log = (cat, icon, title, extra) => modLogSend(env, cat, { icon, title, chat, target: user, actor, extra }).catch(() => { });
    const fail = r => say('❌ Telegram refused: ' + hEsc(r.description || 'unknown error') + '\nMake sure I am an admin with “Ban users” permission.');
    // never act on admins
    if (['warn', 'mute', 'ban'].includes(c.c)) {
        const st = (await tgCall(env, 'getChatMember', { chat_id: chat.id, user_id: user.id })).result?.status;
        if (st === 'creator' || st === 'administrator')
            return void await say('❌ I cannot do that to an admin.');
    }
    const doBan = async (reason) => {
        const r = await tgCall(env, 'banChatMember', { chat_id: chat.id, user_id: user.id });
        if (!r.ok) {
            await fail(r);
            return false;
        }
        await bakWarns(env, warnKey, await getList());
        await env.ZEST.delete(warnKey);
        await log('ban', '🚫', 'Member banned', reason && '📝 Reason: ' + hEsc(reason));
        return true;
    };
    const doMute = async (sec, reason) => {
        const r = await tgCall(env, 'restrictChatMember', { chat_id: chat.id, user_id: user.id, permissions: NO_PERMS, ...(sec ? { until_date: Math.floor(Date.now() / 1000) + sec } : {}) });
        if (!r.ok) {
            await fail(r);
            return false;
        }
        await log('mute', '🔇', 'Member muted', '⏳ Duration: ' + durText(sec) + (reason ? '\n📝 Reason: ' + hEsc(reason) : ''));
        return true;
    };
    switch (c.c) {
        case 'ban': {
            const reason = reasonOf(t.rest);
            if (await doBan(reason))
                await say(`🚫 ${mention(user)} was banned.` + (reason ? `\n📝 Reason: ${hEsc(reason)}` : ''));
            return void await del();
        }
        case 'unban': {
            const r = await tgCall(env, 'unbanChatMember', { chat_id: chat.id, user_id: user.id, only_if_banned: true });
            if (!r.ok)
                return void await fail(r);
            await log('ban', '♻️', 'Member unbanned');
            return void await say(`♻️ ${mention(user)} was unbanned.`);
        }
        case 'mute': {
            const first = t.rest.split(/\s+/)[0], sec = parseDur(first), reason = reasonOf(sec ? t.rest.slice(first.length) : t.rest);
            if (await doMute(sec, reason))
                await say(`🔇 ${mention(user)} was muted (${durText(sec)}).` + (reason ? `\n📝 Reason: ${hEsc(reason)}` : ''));
            return void await del();
        }
        case 'unmute': {
            const g = (await tgCall(env, 'getChat', { chat_id: chat.id })).result?.permissions;
            const r = await tgCall(env, 'restrictChatMember', { chat_id: chat.id, user_id: user.id, permissions: { ...ALL_PERMS, ...(g || {}) } });
            if (!r.ok)
                return void await fail(r);
            await log('mute', '🔊', 'Member unmuted');
            return void await say(`🔊 ${mention(user)} can talk again.`);
        }
        case 'warn': {
            if (await env.ZEST.get(`trust:${chat.id}:${user.id}`))
                return void await say(`🤝 ${mention(user)} is trusted. Use /untrust first.`);
            // /warn 3 [reason]: 3 = the rule number from /rules, shown to the member so they know what they broke
            const pr = parseRuleArg(t.rest);
            if (pr.bad)
                return void await say('ℹ️ The rule number must be between 1 and 100. Example: /warn 3');
            let ruleLine = '';
            if (pr.n) {
                const r = ruleText(await getRules(env), pr.n);
                if (r.numbered && !r.text)
                    return void await say(`❌ There is no rule ${pr.n} in /rules. Nobody was warned.`);
                ruleLine = `📜 Rule ${pr.n}` + (r.text ? ': ' + hEsc(r.text) : '');
            }
            const reason = reasonOf(pr.rest), list = [...await getList(), Date.now()], n = list.length;
            const ruleTail = ruleLine ? '\n' + ruleLine : '';
            if (n >= w.limit) {
                const lastWhy = [pr.n && 'rule ' + pr.n, reason].filter(Boolean).join(' — ');
                const ok = w.action === 'ban' ? await doBan('Reached ' + w.limit + ' warnings' + (lastWhy ? ' — last: ' + lastWhy : '')) : await doMute(w.mins * 60, 'Reached ' + w.limit + ' warnings');
                if (ok) {
                    await bakWarns(env, warnKey, list);
                    await env.ZEST.delete(warnKey);
                    await log('warn', '⚠️', 'Warning limit reached (' + w.limit + '/' + w.limit + ')', [ruleLine, reason && '📝 Reason: ' + hEsc(reason)].filter(Boolean).join('\n'));
                    await say(`⚠️ ${mention(user)} reached ${w.limit}/${w.limit} warnings and was ${w.action === 'ban' ? '🚫 banned' : '🔇 muted for ' + durText(w.mins * 60)}.` + ruleTail + (reason ? `\n📝 Last reason: ${hEsc(reason)}` : ''));
                }
            }
            else {
                await saveWarns(env, warnKey, list);
                // the ladder: warning 1 -> short mute, warning 2 -> longer mute, the limit -> ban (or the mute set in the panel)
                const steps = Array.isArray(w.steps) ? w.steps : WN_DEF.steps, sec = (steps[n - 1] || 0) * 60;
                const muted = sec ? await doMute(sec, `Warning ${n}/${w.limit}` + (pr.n ? ` (rule ${pr.n})` : '')) : false;
                const next = n + 1 >= w.limit ? (w.action === 'ban' ? '🚫 banned' : '🔇 muted for ' + durText(w.mins * 60)) : (steps[n] ? '🔇 muted for ' + durText(steps[n] * 60) : 'another warning');
                await log('warn', '⚠️', `Warning ${n}/${w.limit}`, [ruleLine, reason && '📝 Reason: ' + hEsc(reason), muted && '🔇 Muted for ' + durText(sec)].filter(Boolean).join('\n'));
                await say(`⚠️ <b>Warning ${n}/${w.limit}</b> for ${mention(user)}` + ruleTail + (reason ? `\n📝 Reason: ${hEsc(reason)}` : '') + (muted ? `\n🔇 Muted for ${durText(sec)}.` : '') + `\n\nNext warning: ${next}. Please follow the group rules (/rules).`);
            }
            return void await del();
        }
        case 'unwarn': {
            const list = await getList(), n = list.length;
            if (!n)
                return void await say(`ℹ️ ${mention(user)} has no warnings.`);
            await bakWarns(env, warnKey, list);
            await saveWarns(env, warnKey, list.slice(0, -1));
            await log('warn', '✅', 'Warning removed', `Now: ${n - 1}/${w.limit}`);
            return void await say(`✅ One warning removed from ${mention(user)} (${n - 1}/${w.limit}).`);
        }
        case 'resetwarns': {
            await bakWarns(env, warnKey, await getList());
            await env.ZEST.delete(warnKey);
            await log('warn', '🧽', 'Warnings cleared');
            return void await say(`🧽 All warnings cleared for ${mention(user)}.`);
        }
        case 'warns': {
            const n = await getN();
            return void await say(`📋 ${mention(user)} has ${n}/${w.limit} warning${n === 1 ? '' : 's'}.`);
        }
    }
}
