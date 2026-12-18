// Group command composition root. Domain helpers live in group-shared.js to keep dependencies one-way.
import { QZ_CMDS, quizAnswer, quizCommand } from './games.js';
import { GUARD_CMDS, guardCommand, raidLocked } from './guard.js';
import { LANGS, NAMES, isLang } from './lang.js';
import { MOD_CMDS, modCommand } from './moderation.js';
import { modLogSend } from './modlog.js';
import { isChatAdmin, notesBot } from './notes.js';
import { PT_CMDS, pointsCommand } from './points.js';
import { boardCommand } from './stats.js';
import { SP_CMDS, isTicketReply, supportCommand, ticketReply } from './support.js';
import { isOwner, tgCall } from './telegram.js';
import { hEsc, isGroupChat, parseCmd, botName, getRules, sendWelcome, lg, getWel, wlOf, welText } from './group-shared.js';
export { hEsc, wlOf, isGroupChat, parseCmd, botName, lg, welText, rulesFor, getWel, greeting, sendWelcome, getRules } from './group-shared.js';

export function wantsGroup(u) {
    if (u.callback_query)
        return u.callback_query.data === 'zrules' || /^qz:/.test(u.callback_query.data || '');
    const m = u.message;
    if (!m)
        return false;
    if (m.new_chat_members?.length && isGroupChat(m.chat))
        return true;
    const c = parseCmd(m.text);
    if (isTicketReply(m))
        return true;
    if (!c)
        return isGroupChat(m.chat) && /^#[\p{L}\p{N}_-]/u.test(m.text || ''); // #note in a group
    if (c.c === 'start')
        return ['rules', 'ticket', 'feedback'].includes(c.a);
    if (['menu', 'new', 'stats', 'latest', 'lang', 'cancel'].includes(c.c))
        return isGroupChat(m.chat); // owner panel commands typed in a group
    return [...SP_CMDS, ...QZ_CMDS, ...PT_CMDS, ...GUARD_CMDS, 'rules', 'setrules', 'welcome', 'setwelcome', 'welcometest', 'welcomelang', 'save', 'get', 'notes', 'saved', 'clear', 'del', 'top', 'leaderboard', 'alltop', ...MOD_CMDS].includes(c.c);
}
export async function groupBot(u, env) {
    // fallback button (used only when the bot username could not be read)
    if (/^qz:/.test(u.callback_query?.data || ''))
        return void await quizAnswer(env, u.callback_query);
    if (u.callback_query) {
        const q = u.callback_query, rules = await getRules(env);
        await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id, text: rules.slice(0, 200), show_alert: true });
        return;
    }
    const m = u.message, chat = m.chat;
    if (m.new_chat_members?.length && isGroupChat(chat)) {
        const people = m.new_chat_members.filter(x => !x.is_bot);
        if (people.length && !await raidLocked(env, chat.id))
            await sendWelcome(env, chat, people, m.message_id, false);
        return;
    }
    const c = parseCmd(m.text);
    if (isTicketReply(m))
        return void await ticketReply(u, env, m);
    if (!c)
        return void await notesBot(u, env, m, null); // #note
    const say = (text, extra) => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', link_preview_options: { is_disabled: true }, ...extra });
    const uname = (await botName(env)).toLowerCase();
    if (c.bot && uname && c.bot.toLowerCase() !== uname)
        return; // /cmd@otherbot
    if (['save', 'get', 'notes', 'saved', 'clear'].includes(c.c))
        return void await notesBot(u, env, m, c);
    if (GUARD_CMDS.includes(c.c))
        return void await guardCommand(env, u, m, c);
    if (PT_CMDS.includes(c.c))
        return void await pointsCommand(env, u, m, c);
    if (QZ_CMDS.includes(c.c))
        return void await quizCommand(env, u, m, c);
    if (SP_CMDS.includes(c.c) || (c.c === 'start' && ['ticket', 'feedback'].includes(c.a)))
        return void await supportCommand(env, u, m, c);
    if (c.c === 'rules' || (c.c === 'start' && c.a === 'rules')) {
        await say(hEsc(await getRules(env)), isGroupChat(chat) ? { reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } } : {});
        return;
    }
    if (['top', 'leaderboard', 'alltop'].includes(c.c))
        return void await boardCommand(env, m, c);
    if (MOD_CMDS.includes(c.c))
        return void await modCommand(env, u, m, c);
    if (c.c === 'del') {
        // /del (admins, reply to a message): deletes it and writes it to the admin log
        if (!isGroupChat(chat) || !await isChatAdmin(u, env, m))
            return;
        const tgt = m.reply_to_message;
        if (!tgt)
            return;
        const r = await tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: tgt.message_id });
        await tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: m.message_id });
        if (!r.ok)
            return void await say('❌ I could not delete it. Make me an admin with the “Delete messages” permission.');
        const ex = (tgt.text || tgt.caption || '[media message]').slice(0, 200);
        await modLogSend(env, 'del', { icon: '🗑', title: 'Message deleted', chat, actor: m.from, target: tgt.from, extra: '💬 Message: <i>' + hEsc(ex) + '</i>' });
        return;
    }
    // everything below is owner-only, in the private chat with the bot
    if (['menu', 'new', 'stats', 'latest', 'lang', 'cancel'].includes(c.c)) {
        // panel commands are private-chat only: in a group, give the owner a button that opens the private chat
        if (!env.TG_OWNER || String(m.from?.id) !== String(env.TG_OWNER).trim())
            return;
        const un = await botName(env);
        if (un) {
            const LK = {
                ar: ['🔒 لوحة التحكم بتشتغل في الخاص بس.', '⚙️ افتح لوحة التحكم'],
                en: ['🔒 The control panel only works in private chat.', '⚙️ Open control panel'],
                id: ['🔒 Panel kontrol hanya berfungsi di chat pribadi.', '⚙️ Buka panel kontrol'],
                fa: ['🔒 پنل کنترل فقط در چت خصوصی کار می‌کند.', '⚙️ باز کردن پنل کنترل'],
                de: ['🔒 Die Steuerung funktioniert nur im privaten Chat.', '⚙️ Steuerung öffnen'],
                vi: ['🔒 Bảng điều khiển chỉ hoạt động trong chat riêng.', '⚙️ Mở bảng điều khiển'],
                hi: ['🔒 कंट्रोल पैनल सिर्फ़ प्राइवेट चैट में काम करता है।', '⚙️ कंट्रोल पैनल खोलें'],
                es: ['🔒 El panel de control solo funciona en el chat privado.', '⚙️ Abrir panel de control'],
                pt: ['🔒 O painel de controle só funciona no chat privado.', '⚙️ Abrir painel de controle'],
                zh: ['🔒 控制面板仅在私聊中可用。', '⚙️ 打开控制面板']
            }[lg((await getWel(env)).lang)];
            await say(LK[0], { reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true }, reply_markup: { inline_keyboard: [[{ text: LK[1], url: `https://t.me/${un}` }]] } });
        }
        return;
    }
    if (!await isOwner(u, env))
        return;
    if (c.c === 'setrules') {
        if (!c.a)
            return void await say('اكتب القواعد بعد الأمر في نفس الرسالة:\n<code>/setrules القاعدة الأولى…</code>\n\nلإرجاع القواعد الافتراضية: <code>/setrules reset</code>\n\n<b>القواعد الحالية:</b>\n' + hEsc(await getRules(env)));
        if (c.a.toLowerCase() === 'reset') {
            const rl = lg((await getWel(env)).lang);
            await env.ZEST.delete('bot:rules:' + rl);
            if (rl === 'ar')
                await env.ZEST.delete('bot:rules');
            return void await say('✅ Default rules restored.');
        }
        await env.ZEST.put('bot:rules:' + lg((await getWel(env)).lang), c.a.slice(0, 3500));
        return void await say('✅ اتحفظت القواعد. الأعضاء الجداد هيشوفوها من زرار «القواعد».');
    }
    if (c.c === 'welcome') {
        const w = await getWel(env), a = c.a.toLowerCase();
        if (a === 'on' || a === 'off') {
            await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, on: a === 'on' }));
            return void await say(a === 'on' ? '✅ الترحيب شغال.' : '⏸ الترحيب اتقفل.');
        }
        return void await say(`الترحيب: <b>${w.on ? 'شغال ✅' : 'مقفول ⏸'}</b>\nالنص: ${welText(w, lg(w.lang)) ? 'مخصص' : 'تلقائي (بيتغير كل مرة)'}\nاللغة: <b>${NAMES[isLang(w.lang) ? w.lang : 'ar']}</b>\n\n<code>/welcome on</code> أو <code>/welcome off</code>\n<code>/setwelcome النص</code> — تقدر تستخدم {name} و{group} و{greeting}\n<code>/welcomelang en</code> — لغة الترحيب (النص والقواعد بيتحفظوا للغة الحالية، ولكل اللغات من /menu ← ✍️) (${LANGS.join(' ')})\n<code>/welcometest</code> — معاينة`);
    }
    if (c.c === 'setwelcome') {
        const w = await getWel(env);
        if (!c.a)
            return void await say('اكتب النص بعد الأمر، مثال:\n<code>/setwelcome {greeting} يا {name}، نورتنا في {group}!</code>\n\nللرجوع للنص التلقائي: <code>/setwelcome reset</code>');
        const text = c.a.toLowerCase() === 'reset' ? '' : c.a.slice(0, 800), wl2 = lg(w.lang), texts = { ...w.texts };
        if (text)
            texts[wl2] = text;
        else
            delete texts[wl2];
        await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, texts, ...(text ? {} : { text: '' }) }));
        return void await say(text ? '✅ اتحفظ نص الترحيب. جرّبه بـ /welcometest' : '✅ رجع الترحيب التلقائي.');
    }
    if (c.c === 'welcomelang') {
        const w = await getWel(env), l = c.a.toLowerCase();
        if (!isLang(l))
            return void await say(`لغة الترحيب الحالية: <b>${NAMES[isLang(w.lang) ? w.lang : 'ar']}</b>\n\nاكتب الأمر مع كود اللغة، مثال: <code>/welcomelang en</code>\nالأكواد: <code>${LANGS.join(' ')}</code>\nأو من /menu ← «👋 لغة الترحيب».`);
        await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, lang: l }));
        await say(`✅ لغة الترحيب بقت: <b>${NAMES[l]}</b>`);
        return void await sendWelcome(env, { id: chat.id, title: wlOf(l).grp }, [m.from], 0, true);
    }
    if (c.c === 'welcometest') {
        await sendWelcome(env, { id: chat.id, title: wlOf((await getWel(env)).lang).grp }, [m.from], 0, true);
    }
}
