// x5Update hook (runs first for every update) + /menu More tools
import { BB, CH_DAY, chatReply, chatWants, duelStopped, peerOk } from './aichat.js';
import { DON_AMOUNTS, X5_CMDS, X5_DEF, X5_ITEMS, applyMiniApp, auditLines, auditNote, donationPaid, inviteJoin, makeSource, oldPage, sampleNote, sendDonateOptions, sendInvoice, setSubChannel, siteUrl, sourcesText, subCheckUser, subVerify, summaryRun, supportersText, tldrCommand, uptimeCheck, x5Reply_ } from './extras.js';
import { groupIds } from './games.js';
import { botName, hEsc, isGroupChat, parseCmd } from './group-shared.js';
import { isChatAdmin } from './notes.js';
import { DAYS, ORIGIN, WK_DEF, cfgGet, cfgSet } from './stats-shared.js';
import { plain, underLimit, when } from './support.js';
import { armWebhook, isOwner, tgCall } from './telegram.js';
import { trLast, trNote, transGroup, transPost } from './translate.js';

// ---------- hook: runs first for every update ----------
// returns true when the update is fully handled here
export async function x5Update(u, env, ctx) {
    if (!env.TG_TOKEN)
        return false;
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    if (u.pre_checkout_query) {
        const p = u.pre_checkout_query, ok = x.donate && /^don:/.test(p.invoice_payload || '');
        await tgCall(env, 'answerPreCheckoutQuery', { pre_checkout_query_id: p.id, ok, ...(ok ? {} : { error_message: 'Donations are closed right now.' }) });
        return true;
    }
    const q = u.callback_query;
    if (q) {
        const d = String(q.data || '');
        if (d.startsWith('x5v:'))
            return await subVerify(env, q), true;
        if (d.startsWith('x5o:')) {
            await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id });
            if (!q.message)
                return true;
            const o = await oldPage(env, +d.slice(4) || 0).catch(() => null);
            if (o)
                await tgCall(env, 'editMessageText', { chat_id: q.message.chat.id, message_id: q.message.message_id, text: o.text, parse_mode: 'HTML', link_preview_options: { is_disabled: true }, reply_markup: o.markup || { inline_keyboard: [] } });
            return true;
        }
        if (d.startsWith('x5d:')) {
            const amount = +d.slice(4);
            if (!x.donate || !DON_AMOUNTS.includes(amount) || !q.message)
                return await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id }), true;
            if (q.message.chat.type !== 'private')
                return await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id, url: `https://t.me/${await botName(env)}?start=donate` }), true;
            await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id });
            await sendInvoice(env, q.message.chat.id, q.from, amount);
            return true;
        }
        return false;
    }
    const cp = u.channel_post || u.edited_channel_post;
    if (cp) {
        ctx.waitUntil(trNote(env, cp, x.trans ? 'received' : 'switch is off').catch(() => { }));
        if (x.trans)
            ctx.waitUntil(transPost(env, cp, !!u.edited_channel_post).catch(e => trNote(env, cp, 'error: ' + String(e?.message || e).slice(0, 120))).catch(() => { }));
        return true;
    }
    if (u.chat_member) {
        ctx.waitUntil(inviteJoin(u, env).catch(() => { }));
        return false;
    }
    const m = u.message;
    if (!m)
        return false;
    if (m.successful_payment) {
        await donationPaid(env, m);
        return true;
    }
    const group = isGroupChat(m.chat);
    const duel = group && m.from && !m.from.is_bot && /^\/(duel|stopduel)(?:@\w+)?(?:\s|$)/i.exec(m.text || '');
    if (duel) {
        const stop = duel[1].toLowerCase() === 'stopduel';
        await duelStopped(env, m.chat.id, stop ? 'PUT' : 'DELETE');
        if (stop) {
            await tgCall(env, 'sendMessage', { chat_id: m.chat.id, text: '🛑 Duel stopped.', reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } });
            return true;
        }
        BB.delete(m.chat.id);
    }
    if (x.trans && group)
        ctx.waitUntil(transGroup(env, m).catch(() => { }));
    // forced channel join
    if (group && x.sub && x.chan) {
        if (m.new_chat_members?.length) {
            for (const p of m.new_chat_members)
                ctx.waitUntil(subCheckUser(env, m.chat, p, x, 0).catch(() => { }));
        }
        else if (m.from && !m.sender_chat && (m.text || m.caption || m.photo || m.video || m.document || m.sticker || m.voice || m.audio || m.animation || m.video_note || m.poll)) {
            if (await subCheckUser(env, m.chat, m.from, x, m.message_id).catch(() => false))
                return true;
        }
    }
    // optional bridge: a text message in the linked group (CHAT_BRIDGE = its chat id) also shows in the website chat
    if (group && env.CHAT && env.CHAT_BRIDGE && String(m.chat.id) === String(env.CHAT_BRIDGE).trim() && m.text && m.from && !m.from.is_bot && !m.text.startsWith('/'))
        ctx.waitUntil(env.CHAT.get(env.CHAT.idFromName('main')).fetch('https://do/bridge', { method: 'POST', body: JSON.stringify({ nick: m.from.first_name || m.from.username || 'Telegram', text: m.text }) }).catch(() => { }));
    const c = parseCmd(m.text);
    if (!c) {
        if (group)
            sampleNote(env, ctx, m, x);
        if (x.chat && env.AI && await chatWants(u, env, m, group).catch(() => false)) {
            ctx.waitUntil(chatReply(env, m, group).catch(() => { }));
            if (!group)
                return true;
        }
        return false;
    }
    const un = (await botName(env)).toLowerCase();
    if (c.bot && un && c.bot.toLowerCase() !== un)
        return false;
    if (c.c === 'ask' && x.chat && env.AI && m.from && (!m.from.is_bot || (group && peerOk(env, m)))) {
        if (!c.a)
            await plain(env, m.chat.id, '💬 Write your question after the command, for example: /ask what is Project Zest?', x5Reply_(m, group));
        else
            ctx.waitUntil(chatReply(env, { ...m, text: c.a }, group).catch(() => { }));
        return true;
    }
    if (x.audit)
        auditNote(env, ctx, m, c);
    const name = c.c === 'start' && ['donate', 'app', 'old'].includes(c.a.split(/\s/)[0].toLowerCase()) ? c.a.split(/\s/)[0].toLowerCase() : c.c;
    if (!X5_CMDS.includes(name))
        return false;
    return await x5Command(u, env, ctx, m, c, name, x);
}
async function x5Command(u, env, ctx, m, c, name, x) {
    const chat = m.chat, group = isGroupChat(chat);
    const say = (text, extra) => plain(env, chat.id, text, { ...x5Reply_(m, group), ...extra });
    const arg = c.c === 'start' ? '' : c.a;
    const quiet = () => !underLimit(`x5:${name}:${chat.id}`, 1, 20000); // public commands: once per 20 s per chat
    if (name === 'audit' || name === 'health') {
        if (!await isOwner(u, env))
            return true;
        if (name === 'audit') {
            const l = await auditLines(env);
            await say(l.length ? '📋 <b>Last commands</b>\n\n' + l.map(hEsc).join('\n') : 'No commands recorded yet.');
        }
        else {
            const r = await uptimeCheck(env, false);
            await say(r.length ? '🩺 <b>Status</b>\n\n' + r.map(([l, s]) => `${s.ok ? '✅' : '🚨'} ${hEsc(l)}${s.ok ? '' : ' — ' + hEsc(s.err)}`).join('\n') : 'Set the site URL first (/menu → 🧩 More tools).');
        }
        return true;
    }
    if (name === 'old') {
        if (!x.old || quiet())
            return true;
        const o = await oldPage(env, 0).catch(() => null);
        await say(o ? o.text : '❌ Could not read the releases now.', o?.markup ? { reply_markup: o.markup } : undefined);
        return true;
    }
    if (name === 'supporters') {
        if (!quiet())
            await say(await supportersText(env));
        return true;
    }
    if (name === 'donate') {
        if (!x.donate)
            return true;
        if (group) {
            const bt = await botName(env);
            if (!quiet())
                await say('💝 Donations are done in a private chat with me.', bt ? { reply_markup: { inline_keyboard: [[{ text: '💝 Support the project', url: `https://t.me/${bt}?start=donate` }]] } } : undefined);
            return true;
        }
        const amount = parseInt(arg);
        if (amount >= 1 && amount <= 10000)
            await sendInvoice(env, chat.id, m.from, amount);
        else
            await sendDonateOptions(env, chat.id, m);
        return true;
    }
    if (name === 'app') {
        const url = siteUrl(env, x);
        if (!/^https:\/\//.test(url)) {
            if (!group)
                await say('📱 The Mini App is not set up yet.');
            return true;
        }
        if (group) {
            const bt = await botName(env);
            if (!quiet())
                await say('📱 The Mini App opens in a private chat with me.', bt ? { reply_markup: { inline_keyboard: [[{ text: '📱 Open the Mini App', url: `https://t.me/${bt}?start=app` }]] } } : undefined);
            return true;
        }
        await say('📱 <b>Project Zest</b>\nOpen the website inside Telegram:', { reply_markup: { inline_keyboard: [[{ text: '📥 Download', web_app: { url: url + '/download.html' } }, { text: '📱 Supported devices', web_app: { url: url + '/supported.html' } }], [{ text: '🏠 Home', web_app: { url } }]] } });
        return true;
    }
    if (name === 'tldr') {
        await tldrCommand(env, ctx, m, c);
        return true;
    }
    if (name === 'invite' || name === 'sources') {
        if (!group) {
            if (await isOwner(u, env) && name === 'sources')
                await say(hEsc(await sourcesText(env)));
            return true;
        }
        if (!x.invite || !await isChatAdmin(u, env, m))
            return true;
        if (name === 'sources') {
            await say(hEsc(await sourcesText(env)));
            return true;
        }
        if (!arg) {
            await say('Write a name after the command, for example <code>/invite youtube</code>. Each name gets its own link, and /sources shows how many joined from each.');
            return true;
        }
        const r = await makeSource(env, chat.id, arg);
        await say(r.err ? `❌ ${hEsc(r.err)}\nMake me an admin with “Invite users via link”.` : `🔗 Link for <b>${hEsc(arg.slice(0, 32))}</b>:\n${hEsc(r.link)}`);
        return true;
    }
    return false;
}
// ---------- bot menu: /menu → 🧩 More tools ----------
const pairs = a => a.reduce((r, x, i) => (i % 2 ? r[r.length - 1].push(x) : r.push([x]), r), []);
async function x5View(X, note = '') {
    const { env, show, HOME } = X, x = await cfgGet(env, 'bot:x5', X5_DEF), site = siteUrl(env, x);
    await show(note + ['🧩 More tools (tap to turn on / off)', '',
        `📢 Required channel: ${x.chan ? x.title : 'not set'}`,
        `🌐 Site: ${site || 'not set'}`,
        `🧠 Weekly topics: ${DAYS[(await cfgGet(env, 'bot:weekly', WK_DEF)).day]} 20:00${x.wpub ? ' (also posted in the group)' : ''}`,
        `🌍 Channel translation: ${x.trans ? 'on' : 'off'}`,
        `💬 AI chat: ${x.chat ? 'on' : 'off'} (replies today: ${CH_DAY.n}, no limit until the free AI quota ends)`, await trLast(env),
        `🤖 AI for summaries and translation: ${env.AI ? 'connected' : 'NOT connected (add the "ai" binding and redeploy)'}`, '',
        'Commands: /audit /health (you) • /old /donate /supporters /app /tldr (everyone) • /invite /sources (group admins)',
        'The two summaries keep short text samples of group messages for up to 9 days.'].join('\n'), [...pairs(X5_ITEMS.map(([k, n]) => [`${x[k] ? '✅' : '⬜'} ${n}`, 'x5:t:' + k])),
        [['📋 View log', 'x5:a'], ['💝 Supporters', 'x5:s'], ['🩺 Status', 'x5:u']],
        [['🔗 Sources', 'x5:i'], ['📢 Set channel', 'x5:c'], ['🌐 Site URL', 'x5:w']],
        [['🔍 Check translation', 'x5:wh']],
        [[`${x.wpub ? '✅' : '⬜'} Post in group`, 'x5:p'], ['🧠 Preview summary', 'x5:n']], HOME]);
}
export async function x5Button(X, b, c) {
    const { env, show, ask, HOME } = X, x = await cfgGet(env, 'bot:x5', X5_DEF), back = [[['🧩 More tools', 'x5']], HOME];
    if (!b)
        return x5View(X);
    if (b === 't') {
        if (!X5_ITEMS.some(i => i[0] === c))
            return x5View(X);
        if (!x[c] && c === 'sub' && !x.chan)
            return x5View(X, '⚠️ Set the channel first (📢 Set channel).\n\n');
        const nx = { ...x, [c]: !x[c] };
        await cfgSet(env, 'bot:x5', nx);
        let note = '';
        if (c === 'mini') {
            const r = await applyMiniApp(env, nx);
            if (!r.ok)
                note = '⚠️ Telegram refused: ' + (r.description || 'error') + '. The site URL must start with https://\n\n';
            else if (nx.mini && !siteUrl(env, nx))
                note = '⚠️ Set the site URL first.\n\n';
        }
        if (c === 'trans' && nx.trans) {
            const o = ORIGIN || await env.ZEST.get('bot:origin'), e = o ? await armWebhook(env, o) : 'the site address is not known yet: send /menu once, then try again';
            if (e)
                note = '⚠️ Telegram did not accept the update: ' + e + '\n\n';
            else if (!nx.chan)
                note = 'ℹ️ No channel is set (📢 Set channel), so every channel where the bot is an admin will be translated.\n\n';
        }
        if ((c === 'tldr' || c === 'wsum' || c === 'trans' || c === 'chat') && nx[c] && !env.AI)
            note = '⚠️ Turned on, but the AI binding is missing: it will not work until you add it.\n\n';
        return x5View(X, note);
    }
    if (b === 'p') {
        await cfgSet(env, 'bot:x5', { ...x, wpub: !x.wpub });
        return x5View(X);
    }
    if (b === 'a') {
        const l = await auditLines(env);
        return show(l.length ? '📋 Last commands\n\n' + l.join('\n') : 'No commands recorded yet.', back);
    }
    if (b === 's') {
        const t = (await supportersText(env)).replace(/<[^>]+>/g, '').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>');
        return show(t, back);
    }
    if (b === 'i')
        return show(await sourcesText(env), [[['➕ New source link', 'x5:ni']], ...back]);
    if (b === 'ni')
        return ask('x5i', '🔗 Write a name for the new link (for example: youtube).');
    if (b === 'u') {
        const st = await env.ZEST.get('bot:up', 'json'), l = Object.entries(st?.s || {}).map(([id, s]) => `${s.ok ? '✅' : '🚨'} ${id === 'site' ? 'Website' : 'Download link'}${s.ok ? '' : ' — ' + s.err}\n   ${s.url}\n   checked ${when(s.t)}`);
        return show('🩺 Status\n\n' + (l.join('\n\n') || 'Nothing checked yet.'), [[['🔄 Check now', 'x5:uc']], ...back]);
    }
    if (b === 'uc') {
        await show('🔄 Checking…', [HOME]);
        const r = await uptimeCheck(env, x.uptime);
        return show('🩺 Status\n\n' + (r.map(([l, s]) => `${s.ok ? '✅' : '🚨'} ${l}${s.ok ? '' : ' — ' + s.err}`).join('\n') || 'Set the site URL first (🌐 Set site URL).'), [[['🔄 Check again', 'x5:uc']], ...back]);
    }
    if (b === 'c')
        return ask('x5c', '📢 Forward any message from the channel here, or send its @username / numeric ID.\n\nThe bot must already be an admin of that channel.');
    if (b === 'w')
        return ask('x5u', '🌐 Send the site address (it must start with https://), for example https://projectzest.example.workers.dev');
    if (b === 'wh') {
        const w = (await tgCall(env, 'getWebhookInfo', {})).result || {}, ok = ['channel_post', 'edited_channel_post'].every(k => (w.allowed_updates || []).includes(k));
        let fix = '';
        if (!ok) {
            const o = ORIGIN || await env.ZEST.get('bot:origin');
            fix = o ? (await armWebhook(env, o) || 'fixed now ✅ (post in the channel again)') : 'cannot fix: site address unknown, send /menu once';
        }
        let ch = 'Channel: not set (📢 Set channel)';
        if (x.chan) {
            const me = await tgCall(env, 'getChatMember', { chat_id: x.chan, user_id: +env.TG_TOKEN.split(':')[0] });
            ch = `Channel: ${x.title} • bot is: ${me.result?.status || ('unknown (' + (me.description || '') + ')')}`;
        }
        return show(['🔍 Translation check', '', `Webhook: ${w.url || 'NOT SET'}`, `Telegram sends channel posts: ${ok ? 'yes' : 'NO'}${fix ? ' → ' + fix : ''}`, `Waiting updates: ${w.pending_update_count ?? '?'}`, w.last_error_message ? `Last Telegram error: ${w.last_error_message}` : 'No delivery errors', ch, 'AI: ' + (env.AI ? 'connected' : 'missing'), await trLast(env)].join('\n'), [[['🔄 Check again', 'x5:wh']], ...back]);
    }
    if (b === 'n') {
        if (!env.AI)
            return x5View(X, '⚠️ The AI binding is missing.\n\n');
        await show('🧠 Working on it…', [HOME]);
        const n = await summaryRun(env, true);
        return x5View(X, n ? `✅ Preview sent for ${n} group${n === 1 ? '' : 's'} (above).\n\n` : 'ℹ️ Nothing to summarize yet: fewer than 15 sampled messages, or the weekly summary switch was off.\n\n');
    }
    return x5View(X);
}
export async function x5Reply(X, a, text, update) {
    const { env, send, HOME } = X, back = [[['🧩 More tools', 'x5']], HOME];
    if (a === 'x5c') {
        return send(await setSubChannel(env, update.message, text), back);
    }
    if (!text)
        return send('Please send text.', back);
    if (a === 'x5u') {
        let url;
        try {
            url = new URL(text.trim());
        }
        catch {
            return send('❌ That is not a valid address. It must start with https://', back);
        }
        if (url.protocol !== 'https:')
            return send('❌ The address must start with https://', back);
        const x = await cfgGet(env, 'bot:x5', X5_DEF), nx = { ...x, url: url.origin + url.pathname.replace(/\/+$/, '') };
        await cfgSet(env, 'bot:x5', nx);
        const r = nx.mini ? await applyMiniApp(env, nx) : { ok: true };
        return send('✅ Site address saved: ' + nx.url + (r.ok ? '' : '\n⚠️ Telegram refused the Mini App button: ' + (r.description || '')), back);
    }
    if (a === 'x5i') {
        const g = (await groupIds(env))[0];
        if (!g)
            return send('❌ I do not know any group yet. Add the bot to your group first.', back);
        const r = await makeSource(env, g, text.trim());
        return send(r.err ? '❌ ' + r.err + '\nMake the bot an admin with “Invite users via link”.' : `🔗 Link for ${text.trim().slice(0, 32)}:\n${r.link}\n\n/sources shows how many joined from each link.`, back);
    }
    return send('OK', back);
}
