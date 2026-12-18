// The owner control panel (runBot): menus, releases, suggestions, settings
import { getClean, scanTick } from './cleanup.js';
import { cfg, toHtml } from './core-shared.js';
import { x5Button, x5Reply } from './extras-hook.js';
import { FN_DEF, FN_ITEMS, QUIZ, drawGift, ownQuestions, postDaily, postMow } from './games.js';
import { getWel, rulesFor, sendWelcome, welText, wlOf } from './group-shared.js';
import { FLOOD, GD_DEF, GD_ITEMS, RAID } from './guard.js';
import { ERRS, LANGS, LOCALE, LOGS, NAMES, commandsFor, isLang, t } from './lang.js';
import { NO_PERMS, WN_DEF, WN_MINS, durText } from './moderation.js';
import { modLogSend } from './modlog.js';
import { arPanel } from './panel-ar.js';
import { KARMA_PTS, LEVELS, PT_DEF, PT_ITEMS, STREAK_GOAL, shortName } from './points.js';
import { announceRelease, getReleases, relText, sendPost } from './releases.js';
import { allTimeAll, flushStats, weeklyAll } from './stats.js';
import { AU_DEF, DAYS, ML_DEF, WK_DEF, cfgGet, cfgSet, coverImg } from './stats-shared.js';
import { SP_DEF, SP_ITEMS, answerTicket, closeTicket, getAway, getTicket, openTickets, setAway, when } from './support.js';
import { FIELD_KEYS, armWebhook, buildPost, getLang, hash, parseRelease, short, tgCall, toMarkup } from './telegram.js';

export async function runBot(update, env, ctx, origin, core) {
    const q = update.callback_query, msg = q ? q.message : update.message, chat = msg.chat.id;
    let L = await getLang(env), HOME = [];
    const T = (k, v) => t(L, k, v);
    const P = x => L === 'ar' ? arPanel(x) : x;
    const setLang = l => { L = l; HOME = [['🏠 ' + T('home'), 'm']]; };
    setLang(L);
    const date = ts => new Date(ts).toLocaleString(LOCALE[L], { timeZone: 'Africa/Cairo', dateStyle: 'medium', timeStyle: 'short' });
    const MENU = () => [
        [['📊 ' + T('b_stats'), 'st'], ['🚀 ' + T('b_rel'), 'rl:0']],
        [['➕ ' + T('b_new'), 'n'], ['💬 ' + T('b_sug'), 'sg:0']],
        [['📣 Publish & alerts', 'mg:pub'], ['🛡 Moderation', 'mg:mod']],
        [['⭐ Community', 'mg:com'], ['⚙️ Site & team', 'mg:adm']],
        [['🧩 More tools', 'x5'], ['🌐 ' + T('b_lang'), 'lang']]
    ];
    // sub-menus: the same buttons as before, grouped. Every button keeps its old callback.
    const GROUPS = () => ({
        pub: ['📣 Publish & alerts', [
                [['🔔 ' + T('b_notify'), 'nt'], ['✏️ ' + T('b_custom'), 'an']],
                [['📣 ' + T('b_chan'), 'pc'], ['🎉 Auto release posts', 'au']],
                [['📈 Weekly leaderboard', 'wk']]
            ]],
        mod: ['🛡 Moderation', [
                [['🛡 Protection', 'gd'], ['⚠️ Warnings', 'wn']],
                [['🛡 Admin log', 'ml'], ['💬 Support', 'su']],
                [['🧹 ' + T('b_clean'), 'cl']]
            ]],
        com: ['⭐ Community', [
                [['⭐ Points & activity', 'pf'], ['🎲 Games & rewards', 'fn']],
                [['👋 ' + T('b_wlang'), 'wl'], ['✍️ ' + T('b_wcont'), 'wc']]
            ]],
        adm: ['⚙️ Site & team', [
                [['⚙️ ' + T('b_site'), 'site'], ['👥 ' + T('b_team'), 'tm']],
                [['🗑️ ' + T('b_trash'), 'tr'], ['📜 ' + T('b_log'), 'lg']],
                [['💾 ' + T('b_backup'), 'bk']]
            ]]
    });
    const markup = rows => ({ inline_keyboard: rows.map(r => r.map(([text, data]) => ({ text: P(text), callback_data: data }))) });
    const send = (text, rows = [HOME], extra) => tgCall(env, 'sendMessage', { chat_id: chat, text: P(text).slice(0, 4096), link_preview_options: { is_disabled: true }, reply_markup: markup(rows), ...extra });
    // button presses update the same message, typed messages get a new one
    const show = async (text, rows = [HOME]) => {
        if (!q)
            return send(text, rows);
        text = P(text);
        if (msg.photo) {
            if (text.length > 1024)
                return send(text, rows);
            const c = await tgCall(env, 'editMessageCaption', { chat_id: chat, message_id: msg.message_id, caption: text, reply_markup: markup(rows) });
            if (!c.ok && !/not modified/.test(c.description || ''))
                await send(text, rows);
            return;
        }
        const r = await tgCall(env, 'editMessageText', { chat_id: chat, message_id: msg.message_id, text: text.slice(0, 4096), link_preview_options: { is_disabled: true }, reply_markup: markup(rows) });
        if (!r.ok && !/not modified/.test(r.description || ''))
            await send(text, rows);
    };
    const ask = (tag, text) => send(`${text}\n\n${T('cancel_hint')}\n[${tag}]`, [], { reply_markup: { force_reply: true } });
    const confirm = (text, yes, no = 'm') => show(text, [[['✅ ' + T('ok_b'), yes], ['✖️ ' + T('cancel_b'), no]]]);
    async function api(path, method = 'GET', body) {
        const res = await core.fetch(new Request(origin + '/' + path, { method, headers: { Authorization: 'Bearer ' + env.ADMIN_PASSWORD, 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }), env, ctx);
        const j = await res.json().catch(() => null);
        if (res.ok && j !== null)
            return j;
        const e = j?.error;
        throw new Error(res.status === 401 ? T('err_pw') : e === 'name required' ? T('err_name') : e === 'url must be https' || e === 'bad url' ? T('err_https') : res.status === 404 ? T('err_404') : T('err_status', { s: res.status }));
    }
    const releases = async () => (await api('admin/releases'));
    const release = async (id) => { const r = (await releases()).releases.find(x => x.id === id); if (!r)
        throw new Error(T('no_release')); return r; };
    async function menu(prefix = '') { await show(prefix + T('menu_h'), MENU()); }
    async function stats() {
        const [d, s] = await Promise.all([releases(), api('admin/site')]);
        const top = [...d.releases].sort((a, b) => (b.dl || 0) - (a.dl || 0))[0];
        await show([T('stats_h'), T('st_rel', { n: d.releases.length }), T('st_dl', { n: d.releases.reduce((n, r) => n + (r.dl || 0), 0) }), T('st_subs', { n: d.subs }), top && T('st_top', { name: top.name, n: top.dl || 0 }), T('st_maint', { s: s.maint ? T('on') : T('off') })].filter(Boolean).join('\n'), [[['🔄 ' + T('refresh'), 'st']], HOME]);
    }
    async function list(page) {
        const all = (await releases()).releases, pages = Math.max(1, Math.ceil(all.length / 8));
        page = Math.min(page, pages - 1);
        const rows = all.slice(page * 8, page * 8 + 8).map(r => [[`${short(r.name)} • ⬇ ${r.dl || 0}`, 'r:' + r.id]]);
        const nav = [];
        if (page > 0)
            nav.push(['⬅️ ' + T('prev'), 'rl:' + (page - 1)]);
        if (page < pages - 1)
            nav.push([T('next') + ' ➡️', 'rl:' + (page + 1)]);
        await show(all.length ? T('rel_h', { p: page + 1, n: pages }) : T('rel_none'), [...rows, nav, [['➕ ' + T('b_new'), 'n']], HOME].filter(r => r.length));
    }
    async function details(id) {
        const r = await release(id);
        await show([`🚀 ${r.name}`, r.info, `⬇ ${r.dl || 0} • ${date(r.date)}`, r.url, r.changelog && `\n${T('changes_h')}\n${short(r.changelog, 3000)}`].filter(Boolean).join('\n'), [[['✏️ ' + T('edit_b'), 'e:' + id], ['🗑️ ' + T('del_b'), 'rd:' + id]], [['📣 ' + T('post_b'), 'pb:' + id]], [['⬅️ ' + T('rels_b'), 'rl:0'], ...HOME]]);
    }
    const askNew = () => ask('new', T('ask_new'));
    async function notify(cursor) {
        const r = await api('admin/notify', 'POST', { cursor });
        if (!r.cursor)
            return show(T(cursor ? 'notified_last' : 'notified', { n: r.sent }));
        const key = crypto.randomUUID().slice(0, 12);
        await env.ZEST.put('bot:cur:' + key, r.cursor, { expirationTtl: 3600 });
        await show(T('notified_more', { n: r.sent }), [[['▶️ ' + T('next_batch'), 'nx:' + key]], HOME]);
    }
    async function suggestion(i) {
        const s = await api('admin/suggestions');
        if (!s.length)
            return show(T('sug_none'));
        i = Math.max(0, Math.min(i, s.length - 1));
        const x = s[i], h = await hash(x.key);
        const nav = [];
        if (i > 0)
            nav.push(['⬅️', 'sg:' + (i - 1)]);
        if (i < s.length - 1)
            nav.push(['➡️', 'sg:' + (i + 1)]);
        await show(`${T('sug_h', { i: i + 1, n: s.length })}\n${x.name || T('no_name')} • ${date(x.date)}\n\n${x.text}`, [nav, [['🗑️ ' + T('del_b'), `sd:${h}:${i}`]], HOME].filter(r => r.length));
    }
    const findSug = async (h) => { for (const x of await api('admin/suggestions'))
        if (await hash(x.key) === h)
            return x; throw new Error(T('no_sug')); };
    async function site(s) {
        s = s || await api('admin/site');
        await show(`${T('site_h')}\n${T('site_banner', { v: s.banner || T('hidden') })}\n${T('site_channel', { v: s.channel || T('unset') })}\n${T('st_maint', { s: s.maint ? T('on') : T('off') })}`, [[['📝 ' + T('banner_b'), 'sb'], ['📢 ' + T('channel_b'), 'sc']], [[s.maint ? '✅ ' + T('maint_off_b') : '🔧 ' + T('maint_on_b'), s.maint ? 'sm:0' : 'sm:1']], [['🔗 ' + T('links_b'), 'lk']], HOME]);
    }
    async function saveSite(change) { const s = { ...await api('admin/site'), ...change }; await api('admin/site', 'PUT', s); await site(s); }
    async function team() {
        const m = await api('admin/team');
        await show(m.length ? T('team_h') : T('team_none'), [...m.map(x => [[`❌ ${x.name}`, 'td:' + x.id.slice(0, 16)]]), [['➕ ' + T('add_member_b'), 'ta']], HOME]);
    }
    const findMember = async (p) => { const m = (await api('admin/team')).find(x => x.id.startsWith(p)); if (!m)
        throw new Error(T('no_member')); return m; };
    // the preview message holds exactly the text that will be sent
    const preview = (text, yes) => send(text, [[['✅ ' + T('send_b'), yes], ['✖️ ' + T('cancel_b'), 'x']]]);
    async function channelPost(id) {
        const r = await release(id);
        const text = buildPost(r, origin + '/dl/' + r.id + '?ref=telegram');
        if (text.length > 4096)
            return show(T('too_long'));
        await send(T('preview_hint'), []);
        await preview(text, 'py');
    }
    // the same cover image the channel posts use
    const coverImage = async () => env.SITE_URL ? new URL('post-cover.jpg', env.SITE_URL).href : await env.ZEST.get('site:image') || '';
    async function publish(text) {
        const image = await coverImage();
        const r = await api('admin/publish', 'POST', { text, image });
        await send(r.ok ? T('posted') + (image ? '' : T('no_image')) : T('post_fail', { e: ERRS[r.error] ? T(ERRS[r.error]) : r.error || T('unknown_reason') }));
    }
    // /start: the cover image first, then the menu
    async function welcome() {
        const image = await coverImage();
        // one message: the cover image with the welcome line and the menu title as its caption, menu buttons attached
        if (image) {
            const r = await tgCall(env, 'sendPhoto', { chat_id: chat, photo: image, caption: T('welcome_menu'), reply_markup: markup(MENU()) });
            if (r.ok)
                return;
        }
        await menu();
    }
    async function langPicker() {
        const btns = LANGS.map(l => [(l === L ? '✅ ' : '') + NAMES[l], 'sl:' + l]), rows = [];
        for (let i = 0; i < btns.length; i += 2)
            rows.push(btns.slice(i, i + 2));
        await show(T('lang_h'), [...rows, HOME]);
    }
    async function wlPicker(note = '') {
        const cur = (await getWel(env)).lang || 'ar';
        const btns = LANGS.map(l => [(l === cur ? '✅ ' : '') + NAMES[l], 'swl:' + l]), rows = [];
        for (let i = 0; i < btns.length; i += 2)
            rows.push(btns.slice(i, i + 2));
        await show(note + T('wlang_h'), [...rows, HOME]);
    }
    async function setWelLang(l) {
        if (!isLang(l))
            return wlPicker();
        const w = await getWel(env);
        await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, lang: l }));
        await sendWelcome(env, { id: chat, title: wlOf(l).grp }, [q ? q.from : msg.from], 0, true);
        await wlPicker(T('wlang_done', { l: NAMES[l] }) + '\n\n');
    }
    async function wcPicker() {
        const w = await getWel(env);
        const btns = await Promise.all(LANGS.map(async (l) => [(w.texts?.[l] || await env.ZEST.get('bot:rules:' + l) ? '✏️ ' : '') + NAMES[l], 'wc2:' + l])), rows = [];
        for (let i = 0; i < btns.length; i += 2)
            rows.push(btns.slice(i, i + 2));
        await show(T('wc_h'), [...rows, HOME]);
    }
    async function wcView(l, note = '') {
        if (!isLang(l))
            return wcPicker();
        const w = await getWel(env), wt = welText(w, l), r = await rulesFor(env, l);
        const body = T('wc_view', { l: NAMES[l], w: wt ? '(' + T('wc_c') + ')\n' + wt.slice(0, 600) : T('wc_dw'), rt: T(r.custom ? 'wc_c' : 'wc_d'), r: r.text.slice(0, 2200) });
        await show(note + body, [[['✏️ ' + T('wc_b_w').replace(/^✏️\s*/, ''), 'ww:' + l], ['✏️ ' + T('wc_b_r').replace(/^✏️\s*/, ''), 'wr:' + l]],
            [[T('wc_b_xw'), 'wx:' + l], [T('wc_b_xr'), 'wy:' + l]], [[T('wc_b_p'), 'wp:' + l], ['⬅️ ' + T('back'), 'wc']], HOME]);
    }
    async function wcPreview(l) {
        if (!isLang(l))
            return wcPicker();
        await sendWelcome(env, { id: chat, title: wlOf(l).grp }, [q ? q.from : msg.from], 0, true, l);
        await send((await rulesFor(env, l)).text, [[['⬅️ ' + T('back'), 'wc2:' + l]]]);
    }
    async function cleanView(note = '') {
        const cfg = await getClean(env), gl = await env.ZEST.list({ prefix: 'grp:' });
        await show(note + T('clean_h', { s: T(cfg.on ? 'clean_st_on' : 'clean_st_off'), g: gl.keys.length, r: cfg.removed || 0 }), [[[cfg.on ? '⏸ ' + T('clean_off_b') : '▶️ ' + T('clean_on_b'), 'clt'], ['🔍 ' + T('clean_now_b'), 'cln']], HOME]);
    }
    const onoff = b => b ? 'ON ✅' : 'OFF ⏸';
    const toAuto = [[['🎉 Auto posts', 'au']], HOME];
    async function weeklyView(note = '') {
        const w = await cfgGet(env, 'bot:weekly', WK_DEF);
        await flushStats(env);
        const texts = await weeklyAll(env);
        const foot = `\n\n⚙️ Counting & auto report: ${onoff(w.on)}` + (w.on ? `\n📅 Full report sent to you privately every ${DAYS[w.day]} at 20:00 (Cairo time).\n👥 Members can check their own rank with /top (this week) and /alltop (all time): ${onoff(w.pub)}` : '\n⏸ Counting is paused: messages are not being recorded.');
        await show((note + texts.join('\n\n— — —\n\n')).slice(0, 3500) + foot, [[[w.on ? '⏸ Turn off' : '▶️ Turn on', 'wkt'], ['📅 Day: ' + DAYS[w.day].slice(0, 3), 'wkd']], [[`👥 Members /top: ${w.pub ? 'ON' : 'OFF'}`, 'wkp'], ['🏆 All-time', 'wka']], [['📨 Send report now', 'wkn'], ['🔄 Refresh', 'wk']], HOME]);
    }
    async function autoView(note = '') {
        const a = await cfgGet(env, 'bot:auto', AU_DEF), site = await cfg(env), gn = (await env.ZEST.list({ prefix: 'grp:' })).keys.length;
        await show(note + [`🎉 Auto release posts: ${onoff(a.on)}`, '',
            'When you add a new ROM release (from this bot or the web admin panel) it is posted automatically with the cover image and a ⬇️ Download button. Old releases are never re-posted.', '',
            `📣 Channel: ${onoff(a.ch)} (${site.channel || 'not set — see ⚙️ Site settings'})`,
            `👥 Groups: ${onoff(a.grp)} (${gn} group${gn === 1 ? '' : 's'} where the bot is)`, '',
            'Tip: use 👁 Preview first to see exactly what will be posted.'].join('\n'), [[[a.on ? '⏸ Turn off' : '▶️ Turn on', 'aut']], [[`📣 Channel: ${a.ch ? 'ON' : 'OFF'}`, 'auc'], [`👥 Groups: ${a.grp ? 'ON' : 'OFF'}`, 'aug']], [['👁 Preview (to me)', 'aup'], ['🚀 Post latest now', 'aun']], HOME]);
    }
    async function autoToggle() {
        const a = await cfgGet(env, 'bot:auto', AU_DEF);
        if (a.on) {
            await cfgSet(env, 'bot:auto', { ...a, on: false });
            return autoView();
        }
        // turning on: remember every release that exists now, so only NEW ones are posted from here on
        let rels;
        try {
            rels = await getReleases(env, origin);
        }
        catch (e) {
            return autoView('❌ ' + e.message + '\n\n');
        }
        await cfgSet(env, 'bot:auto', { ...a, on: true, base: true, seen: rels.map(r => r.id).slice(0, 100) });
        return autoView('✅ Turned on. Existing releases will not be posted, only new ones from now on.\n\n');
    }
    async function autoPreview() {
        const r = (await getReleases(env, origin))[0];
        if (!r)
            return show('No releases yet.', toAuto);
        const { text, link } = relText(r, origin);
        await send('👁 This is how the latest release (“' + r.name + '”) would be posted:', []);
        await sendPost(env, chat, toHtml(text), await coverImg(env), link);
        await send('Preview only. Nothing was posted to the channel or groups.', toAuto);
    }
    async function autoNow() {
        const a = await cfgGet(env, 'bot:auto', AU_DEF);
        if (!a.ch && !a.grp)
            return show('Both Channel and Groups are OFF. Turn one on first.', toAuto);
        const r = (await getReleases(env, origin))[0];
        if (!r)
            return show('No releases yet.', toAuto);
        const res = await announceRelease(env, r, origin, a);
        await show('🚀 “' + r.name + '”\n' + (res.ok.length ? '✅ Posted to: ' + res.ok.join(', ') : '') + (res.bad.length ? '\n⚠️ ' + res.bad.join('\n⚠️ ') : ''), toAuto);
    }
    async function warnView(note = '') {
        const w = await cfgGet(env, 'bot:warn', WN_DEF);
        await show(note + ['⚠️ Warnings & moderation commands', '',
            `Warnings before action: ${w.limit}`,
            `When the limit is reached: ${w.action === 'ban' ? '🚫 Ban' : '🔇 Mute for ' + durText(w.mins * 60)}`,
            `Mute before that: ${(Array.isArray(w.steps) ? w.steps : WN_DEF.steps).map((m, i) => (i + 1) + ': ' + durText(m * 60)).join(', ') || 'none'}`, '',
            'Commands (group admins only — reply to the member\'s message, or add their numeric ID):',
            '/warn 3 (rule number) • /warn [reason] • /unwarn • /warns • /resetwarns',
            '/mute [30m|2h|1d] [reason] • /unmute',
            '/ban [reason] • /unban', '',
            '/warns with no reply shows your own warnings (any member).',
            'Every action is also sent to the 🛡 Admin log. The bot must be an admin with ban/restrict permission.'].join('\n'), [[['➖', 'wnl:-'], [`Limit: ${w.limit}`, 'wnl:='], ['➕', 'wnl:+']],
            [[`Action: ${w.action === 'ban' ? '🚫 Ban' : '🔇 Mute'} (tap to switch)`, 'wna']],
            ...(w.action === 'mute' ? [[[`Mute length: ${durText(w.mins * 60)} (tap to change)`, 'wnm']]] : []),
            HOME]);
    }
    async function modView(note = '') {
        const c = await cfgGet(env, 'bot:modlog', ML_DEF), k = { ...ML_DEF.cats, ...c.cats }, t = x => x ? '✅' : '⬜';
        await show(note + [`🛡 Admin log: ${onoff(c.on)}`, `📍 Log channel: ${c.chat ? (c.title || c.chat) : 'not set'}`, '',
            'Every ban, kick, unban, mute, unmute and admin change in your groups is sent to the log channel, with who did it and when.',
            'Deleted messages: Telegram does not tell bots about deletions, so the log records deletions made with /del (an admin replies to a message with /del).', '',
            'Needs: the bot is an admin in the group (to see these events) and an admin in the log channel (to post).'].join('\n'), [[[c.on ? '⏸ Turn off' : '▶️ Turn on', 'mlt'], ['📍 Set log channel', 'mls']],
            [[`${t(k.ban)} Bans & kicks`, 'mlc:ban'], [`${t(k.mute)} Mutes`, 'mlc:mute']],
            [[`${t(k.admin)} Admin changes`, 'mlc:admin'], [`${t(k.del)} /del deletions`, 'mlc:del']],
            [[`${t(k.warn)} Warnings`, 'mlc:warn']],
            [['🧪 Send test', 'mlx']], HOME]);
    }
    async function guardView() {
        const g = await cfgGet(env, 'bot:guard', GD_DEF);
        await show(['🛡 Protection (tap to turn on / off)', '',
            `🌊 More than ${FLOOD.max} messages in ${FLOOD.secs} s: muted for ${durText(FLOOD.mute)}.`,
            `🚨 More than ${RAID.max} joins in ${RAID.secs / 60} min: new joins removed for ${RAID.lock / 60} min (/unlock).`,
            '🔗 Messages with blocked domains are deleted. Your list (here in private): /blocklink • /unblocklink • /blocklist',
            '🔍 You get a private alert for a new member with no username and no photo.',
            '⌛ Each warning is removed 30 days after it was given.', '',
            'In the group (admins, reply to a message): /trust • /untrust • /trusted • /restorewarns', '',
            'The bot must be a group admin with “Delete messages” and “Ban users”. After an update, send /menu once. Changes take up to a minute.'].join('\n'), [...GD_ITEMS.map(([k, n]) => [[`${g[k] ? '✅' : '⬜'} ${n}`, 'gdt:' + k]]), HOME]);
    }
    async function pointsView() {
        const f = await cfgGet(env, 'bot:points', PT_DEF);
        await show(['⭐ Points & activity (tap to turn on / off)', '',
            `🏅 1 message = 1 point, 1 helper point = ${KARMA_PTS} points.`,
            LEVELS.map(([n, name]) => `${name}: ${n}+`).join(' → '),
            `🔥 Active ${STREAK_GOAL} days in a row earns a ⭐ on the card.`,
            '🤝 Reply “thanks”, “شكرا” or 👍 to a message: its writer gets a helper point (once an hour per pair).',
            '🪪 /me: any member sees their card.',
            '🔎 /info (admins, reply to a message or add the ID): the member\'s record.', '',
            'Changes take up to a minute.'].join('\n'), [...PT_ITEMS.map(([k, n]) => [[`${f[k] ? '✅' : '⬜'} ${n}`, 'pft:' + k]]), HOME]);
    }
    async function funView(note = '') {
        const f = await cfgGet(env, 'bot:fun', FN_DEF), own = (await ownQuestions(env)).length;
        await show(note + ['🎲 Games & rewards (tap to turn on / off)', '',
            `❓ Daily question: posted at ${f.hour}:00 (Cairo). First correct answer gets 1 point.`,
            `🎮 Admins start a game in the group: /quiz 5 • /endquiz. Anyone: /quiztop`,
            `👑 Member of the week: ${DAYS[(await cfgGet(env, 'bot:weekly', WK_DEF)).day]} at 20:00 (day is set in 📈 Weekly leaderboard).`,
            `🎁 Gift: 1st of the month at 18:00, random pick from the 10 most active (last 28 days).`,
            `Prize: ${f.prize}`,
            '❤️ The 3 most reacted messages appear in /top and the weekly report.', '',
            'Admins are not picked for the week or the gift.',
            `Questions: ${QUIZ.length} built in, ${own} yours. Here in private: /addq • /questions • /delq`].join('\n'), [...FN_ITEMS.map(([k, n]) => [[`${f[k] ? '✅' : '⬜'} ${n}`, 'fnt:' + k]]),
            [[`🕖 Question time: ${f.hour}:00 (tap)`, 'fnh'], ['✏️ Prize text', 'fnp']],
            [['❓ Post question now', 'fna:q'], ['👑 Post member now', 'fna:m']],
            [['🎁 Draw gift now', 'fna:g']], HOME]);
    }
    async function funNow(k) {
        const n = k === 'q' ? await postDaily(env) : k === 'm' ? await postMow(env) : await drawGift(env);
        return funView(n ? `✅ Posted in ${n} group${n === 1 ? '' : 's'}.\n\n` : '⚠️ Nothing was posted: no group, no counted messages yet, or the bot is not an admin.\n\n');
    }
    async function supView(note = '') {
        const f = await cfgGet(env, 'bot:sup', SP_DEF), open = await openTickets(env), a = (await getAway(env))[msg.chat.id];
        await show(note + ['💬 Support (tap to turn on / off)', '',
            '📮 Members send /feedback to me in private: you get the text without a name.',
            '🚩 Reply to a message with /report: you get it here with action buttons.',
            '🎫 /ticket in private opens a numbered ticket. Answer with ✍️ Reply, or reply to its message.',
            '⏰ A member\'s question (with ? or ؟) with no reply for 2 hours is sent to you (checked hourly).',
            '💤 /away 3d note • /back (you and group admins).', '',
            `Open tickets: ${open.length}`,
            a ? `Your status: away until ${when(a.until)}` : 'Your status: here', '',
            'Changes take up to a minute.'].join('\n'), [...SP_ITEMS.map(([k, n]) => [[`${f[k] ? '✅' : '⬜'} ${n}`, 'sut:' + k]]),
            ...open.slice(0, 8).map(([n, x]) => [[`🎫 #${n} ${shortName(x.from)}`, 'tkv:' + n]]),
            a ? [['✅ I am back', 'sua:0']] : [['💤 Away 1 day', 'sua:1'], ['3 days', 'sua:3'], ['7 days', 'sua:7']], HOME]);
    }
    async function ticketView(n) {
        const x = await getTicket(env, n);
        if (!x)
            return supView('ℹ️ Ticket not found.\n\n');
        const log = x.log.map(([who, text]) => `${who === 'admin' ? '🛡 You' : '👤 Member'}: ${text}`).join('\n\n');
        await show(`🎫 Ticket ${n} — ${shortName(x.from)} • ${x.open ? 'open' : 'closed'}\n\n${log.slice(-3500)}`, [[['✍️ Reply', 'tkr:' + n], ['✅ Close', 'tkc:' + n]], [['💬 Support', 'su']], HOME]);
    }
    async function reportAct(act, gid, mid) {
        const key = `rep:${gid}:${mid}`, rec = await env.ZEST.get(key, 'json'), base = msg.text || '🚩 Report';
        if (!rec)
            return show(base + '\n\n⌛ This report is already handled or expired.');
        const again = [[['🔇 Mute 1h', `rpt:m:${gid}:${mid}`], ['🚫 Ban', `rpt:b:${gid}:${mid}`]], [['✅ Done', `rpt:i:${gid}:${mid}`]], HOME];
        if (act === 'i') {
            await env.ZEST.delete(key);
            return show(base + '\n\n✅ Closed.');
        }
        if ((act === 'm' || act === 'b') && !rec.u)
            return show(base + '\n\n⚠️ This sender cannot be muted or banned from here.', again);
        let r;
        if (act === 'd')
            r = await tgCall(env, 'deleteMessage', { chat_id: +gid, message_id: +mid });
        else if (act === 'm')
            r = await tgCall(env, 'restrictChatMember', { chat_id: +gid, user_id: rec.u, permissions: NO_PERMS, until_date: Math.floor(Date.now() / 1000) + 3600 });
        else if (act === 'b') {
            r = await tgCall(env, 'banChatMember', { chat_id: +gid, user_id: rec.u });
            if (r.ok)
                await tgCall(env, 'deleteMessage', { chat_id: +gid, message_id: +mid });
        }
        else
            return supView();
        if (!r.ok)
            return show(base + '\n\n❌ Telegram refused: ' + (r.description || 'unknown error'), again);
        const done = { d: '🗑 Message deleted.', m: '🔇 Muted for 1 hour.', b: '🚫 Banned.' }[act];
        await modLogSend(env, act === 'd' ? 'del' : act === 'm' ? 'mute' : 'ban', { icon: '🚩', title: done + ' (from a report)', chat: { id: +gid, title: (await env.ZEST.get('grp:' + gid)) || gid }, actor: q.from, target: rec.u ? { id: rec.u, first_name: 'Member' } : null });
        if (act !== 'd')
            await env.ZEST.delete(key);
        return show(base + '\n\n' + done, act === 'd' ? again : [HOME]);
    }
    async function setLogChat(fm, text) {
        const back = [[['🛡 Admin log', 'ml']], HOME];
        const fo = fm.forward_origin?.chat || fm.forward_from_chat, raw = fo ? fo.id : text.trim();
        if (!fo && !/^(-?\d{5,}|@\w{4,})$/.test(raw))
            return send('❌ Forward a message from the log channel, or send its @username / numeric ID.', back);
        const info = await tgCall(env, 'getChat', { chat_id: raw });
        if (!info.ok)
            return send('❌ I can\'t find that chat. Add the bot there as an admin first, then try again.\n' + (info.description || ''), back);
        const x = await tgCall(env, 'sendMessage', { chat_id: info.result.id, text: '✅ Admin log connected. Moderation events will appear here.', disable_notification: true });
        if (!x.ok)
            return send('❌ The bot can\'t post there. Make it an admin with the “Post messages” permission.\n' + (x.description || ''), back);
        const c = await cfgGet(env, 'bot:modlog', ML_DEF), title = (info.result.title || info.result.username || '').slice(0, 60);
        await cfgSet(env, 'bot:modlog', { ...c, chat: String(info.result.id), title, on: true });
        return send('✅ Log channel saved: ' + title + '\nThe admin log is ON.', back);
    }
    async function setLanguage(l) {
        if (!isLang(l))
            return langPicker();
        await env.ZEST.put('bot:lang', l);
        setLang(l);
        await tgCall(env, 'setMyCommands', { commands: commandsFor(l) });
        await menu(T('lang_done') + '\n\n');
    }
    async function button(data) {
        const [a, b, c] = data.split(':');
        const done = () => tgCall(env, 'editMessageReplyMarkup', { chat_id: chat, message_id: msg.message_id, reply_markup: { inline_keyboard: [] } });
        switch (a) {
            case 'm': return menu();
            case 'x':
                await done();
                return send(T('canceled'));
            case 'lang': return langPicker();
            case 'sl': return setLanguage(b);
            case 'wl': return wlPicker();
            case 'wc': return wcPicker();
            case 'cl': return cleanView();
            case 'wk': return weeklyView();
            case 'wkt': {
                const w = await cfgGet(env, 'bot:weekly', WK_DEF);
                await cfgSet(env, 'bot:weekly', { ...w, on: !w.on });
                return weeklyView();
            }
            case 'wkd': {
                const w = await cfgGet(env, 'bot:weekly', WK_DEF);
                await cfgSet(env, 'bot:weekly', { ...w, day: (w.day + 1) % 7 });
                return weeklyView();
            }
            case 'wkp': {
                const w = await cfgGet(env, 'bot:weekly', WK_DEF);
                await cfgSet(env, 'bot:weekly', { ...w, pub: !w.pub });
                return weeklyView();
            }
            case 'wka': {
                await flushStats(env);
                for (const x of await allTimeAll(env))
                    await send(x, []);
                return send('☝️ All-time leaderboard.', [[['📈 Weekly leaderboard', 'wk']], HOME]);
            }
            case 'wkn': {
                await flushStats(env);
                for (const x of await weeklyAll(env, true))
                    await send(x, []);
                return send('☝️ Weekly leaderboard sent.', [[['📈 Weekly leaderboard', 'wk']], HOME]);
            }
            case 'au': return autoView();
            case 'aut': return autoToggle();
            case 'auc': {
                const a = await cfgGet(env, 'bot:auto', AU_DEF);
                await cfgSet(env, 'bot:auto', { ...a, ch: !a.ch });
                return autoView();
            }
            case 'aug': {
                const a = await cfgGet(env, 'bot:auto', AU_DEF);
                await cfgSet(env, 'bot:auto', { ...a, grp: !a.grp });
                return autoView();
            }
            case 'aup': return autoPreview();
            case 'aun': return confirm('Post the latest release now to the selected places (channel / groups)?', 'auy', 'au');
            case 'auy':
                await done();
                return autoNow();
            case 'ml': return modView();
            case 'wn': return warnView();
            case 'gd': return guardView();
            case 'pf': return pointsView();
            case 'fn': return funView();
            case 'su': return supView();
            case 'mg': {
                const g = GROUPS()[b];
                return g ? show(g[0], [...g[1], HOME]) : menu();
            }
            case 'x5': return x5Button({ env, q, msg, chat, show, send, ask, confirm, HOME }, b, c);
            case 'sut': {
                const f = await cfgGet(env, 'bot:sup', SP_DEF);
                if (Object.hasOwn(SP_DEF, b))
                    await cfgSet(env, 'bot:sup', { ...f, [b]: !f[b] });
                return supView();
            }
            case 'sua': {
                const d = [0, 1, 3, 7].includes(+b) ? +b : 0;
                await setAway(env, q.from, d * 86400, '');
                return supView();
            }
            case 'tkv': return ticketView(+b);
            case 'tkr': return ask('tk:' + (+b), `✍️ Write your answer for ticket ${+b}.`);
            case 'tkc': return send(await closeTicket(env, +b), [[['💬 Support', 'su']], HOME]);
            case 'rpt': {
                const [, act, gid, mid] = data.split(':');
                return reportAct(act, gid, mid);
            }
            case 'fnt': {
                const f = await cfgGet(env, 'bot:fun', FN_DEF);
                if (FN_ITEMS.some(x => x[0] === b))
                    await cfgSet(env, 'bot:fun', { ...f, [b]: !f[b] });
                return funView();
            }
            case 'fnh': {
                const f = await cfgGet(env, 'bot:fun', FN_DEF);
                await cfgSet(env, 'bot:fun', { ...f, hour: f.hour >= 23 ? 9 : f.hour + 1 });
                return funView();
            }
            case 'fnp': return ask('prize', '🎁 Write the prize text.');
            case 'fna':
                if (!['q', 'm', 'g'].includes(b))
                    return funView();
                return confirm({ q: 'Post a new question in your groups now?', m: 'Post the member of the week in your groups now?', g: 'Draw the gift winner in your groups now?' }[b], 'fny:' + b, 'fn');
            case 'fny':
                await done();
                return ['q', 'm', 'g'].includes(b) ? funNow(b) : funView();
            case 'pft': {
                const f = await cfgGet(env, 'bot:points', PT_DEF);
                if (Object.hasOwn(PT_DEF, b))
                    await cfgSet(env, 'bot:points', { ...f, [b]: !f[b] });
                return pointsView();
            }
            case 'gdt': {
                const g = await cfgGet(env, 'bot:guard', GD_DEF);
                if (Object.hasOwn(GD_DEF, b))
                    await cfgSet(env, 'bot:guard', { ...g, [b]: !g[b] });
                return guardView();
            }
            case 'wnl': {
                const w = await cfgGet(env, 'bot:warn', WN_DEF);
                await cfgSet(env, 'bot:warn', { ...w, limit: Math.max(2, Math.min(10, w.limit + (b === '+' ? 1 : b === '-' ? -1 : 0))) });
                return warnView();
            }
            case 'wna': {
                const w = await cfgGet(env, 'bot:warn', WN_DEF);
                await cfgSet(env, 'bot:warn', { ...w, action: w.action === 'ban' ? 'mute' : 'ban' });
                return warnView();
            }
            case 'wnm': {
                const w = await cfgGet(env, 'bot:warn', WN_DEF), i = WN_MINS.indexOf(w.mins);
                await cfgSet(env, 'bot:warn', { ...w, mins: WN_MINS[(i + 1) % WN_MINS.length] });
                return warnView();
            }
            case 'mlt': {
                const c = await cfgGet(env, 'bot:modlog', ML_DEF);
                if (!c.on && !c.chat)
                    return modView('⚠️ Set the log channel first.\n\n');
                await cfgSet(env, 'bot:modlog', { ...c, on: !c.on });
                return modView();
            }
            case 'mls': return ask('logch', '📍 Forward any message from your log channel here, or send its @username / numeric ID.\n\nThe bot must already be an admin of that channel.');
            case 'mlc': {
                const c = await cfgGet(env, 'bot:modlog', ML_DEF), k = { ...ML_DEF.cats, ...c.cats };
                if (!(b in k))
                    return modView();
                k[b] = !k[b];
                await cfgSet(env, 'bot:modlog', { ...c, cats: k });
                return modView();
            }
            case 'mlx': {
                const c = await cfgGet(env, 'bot:modlog', ML_DEF);
                if (!c.on || !c.chat)
                    return modView('⚠️ Turn the log on and set a channel first.\n\n');
                await modLogSend(env, 'test', { icon: '🧪', title: 'Test event', chat: { id: 0, title: 'Zest bot' }, actor: q.from });
                return modView('🧪 Test sent. Check your log channel.\n\n');
            }
            case 'clt': {
                const c = await getClean(env);
                await env.ZEST.put('bot:clean', JSON.stringify({ ...c, on: !c.on }));
                return cleanView();
            }
            case 'cln': {
                await show(T('clean_now_b') + '…', [HOME]);
                const r = await scanTick(env, true, L);
                return cleanView(T('clean_res', { c: r.checked, r: r.removed }) + '\n\n');
            }
            case 'wc2': return wcView(b);
            case 'ww': return isLang(b) ? ask('ww:' + b, T('wc_ask_w', { l: NAMES[b] })) : wcPicker();
            case 'wr': return isLang(b) ? ask('wr:' + b, T('wc_ask_r', { l: NAMES[b] })) : wcPicker();
            case 'wx': {
                if (!isLang(b))
                    return wcPicker();
                const w = await getWel(env), texts = { ...w.texts };
                delete texts[b];
                await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, texts, text: b === (w.lang || 'ar') ? '' : w.text }));
                return wcView(b, T('wc_reset') + '\n\n');
            }
            case 'wy': {
                if (!isLang(b))
                    return wcPicker();
                await env.ZEST.delete('bot:rules:' + b);
                if (b === 'ar')
                    await env.ZEST.delete('bot:rules');
                return wcView(b, T('wc_reset') + '\n\n');
            }
            case 'wp': return wcPreview(b);
            case 'swl': return setWelLang(b);
            case 'st': return stats();
            case 'rl': return list(+b || 0);
            case 'r': return details(b);
            case 'n': return askNew();
            case 'ny': {
                await done();
                const body = parseRelease(msg.text.slice(msg.text.indexOf('\n') + 1));
                const r = await api('admin/releases', 'POST', body);
                const id = r?.id || (await releases()).releases.find(x => x.name === body.name && x.url === body.url)?.id;
                return send(T('new_posted', { name: body.name }), [[['🔔 ' + T('notify_b'), 'nt']], ...(id ? [[['📣 ' + T('post_b'), 'pb:' + id]]] : []), HOME]);
            }
            case 'e': return show(T('edit_which'), [...Object.entries(FIELD_KEYS).map(([k, v]) => [[T(v), `ef:${b}:${k}`]]), [['⬅️ ' + T('back'), 'r:' + b]]]);
            case 'ef': return ask(`edit:${b}:${c}`, T('edit_ask', { f: T(FIELD_KEYS[c]) }) + (c === 'info' || c === 'changelog' ? T('clear_hint') : ''));
            case 'rd': {
                const r = await release(b);
                return confirm(T('del_confirm', { name: r.name }), 'ry:' + b, 'r:' + b);
            }
            case 'ry':
                await done();
                await api('admin/releases/' + b, 'DELETE');
                return show(T('deleted'), [[['🚀 ' + T('rels_b'), 'rl:0'], ...HOME]]);
            case 'nt': return confirm(T('notify_confirm'), 'nty');
            case 'nty':
                await done();
                return notify();
            case 'nx': {
                const cur = await env.ZEST.get('bot:cur:' + b);
                await done();
                if (!cur)
                    return show(T('expired'));
                await env.ZEST.delete('bot:cur:' + b);
                return notify(cur);
            }
            case 'an': return ask('announce', T('ann_ask'));
            case 'ay':
                await done();
                await api('admin/announce', 'POST', { text: msg.text });
                return notify();
            case 'pc': return ask('post', T('post_ask'));
            case 'pb': return channelPost(b);
            case 'py':
                await done();
                return publish(msg.text);
            case 'sg': return suggestion(+b || 0);
            case 'sd': {
                const x = await findSug(b);
                return confirm(T('sug_del_confirm', { text: short(x.text, 500) }), `sy:${b}:${c}`, 'sg:' + c);
            }
            case 'sy': {
                await done();
                const x = await findSug(b);
                await api('admin/suggestions/' + encodeURIComponent(x.key), 'DELETE');
                return show(T('deleted'), [[['💬 ' + T('b_sug'), 'sg:0'], ...HOME]]);
            }
            case 'site': return site();
            case 'sb': return ask('banner', T('banner_ask'));
            case 'sc': return ask('channel', T('channel_ask'));
            case 'sm': return saveSite({ maint: b === '1' });
            case 'lk': {
                const l = await api('admin/links');
                return show(T('links_h') + '\n' + (l.map(x => `${x.ok ? '✅' : '⚠️'} ${x.name} (${x.status || T('no_response')})`).join('\n') || T('no_data')), [[['⬅️ ' + T('settings_b'), 'site'], ...HOME]]);
            }
            case 'tm': return team();
            case 'ta': return ask('member', T('member_ask'));
            case 'td': {
                const m = await findMember(b);
                return confirm(T('member_del_confirm', { name: m.name }), 'ty:' + b, 'tm');
            }
            case 'ty': {
                await done();
                const m = await findMember(b);
                await api('admin/team/' + m.id, 'DELETE');
                return show(T('member_deleted'), [[['👥 ' + T('b_team'), 'tm'], ...HOME]]);
            }
            case 'del': return tgCall(env, 'deleteMessage', { chat_id: chat, message_id: msg.message_id });
            case 'tr': {
                const x = await api('admin/trash');
                return show(x.length ? T('trash_h') : T('trash_empty'), [...x.slice(0, 20).map(r => [[`↩️ ${short(r.name)}`, 'tu:' + r.id]]), HOME]);
            }
            case 'tu':
                await done();
                await api('admin/trash/' + b, 'POST');
                return show(T('restored'), [[['🚀 ' + T('rels_b'), 'rl:0'], ...HOME]]);
            case 'lg': {
                const action = x => { const m = LOGS.find(([ar]) => String(x).startsWith(ar)); return m ? T(m[1]) + String(x).slice(m[0].length) : x; };
                const l = (await api('admin/log')).filter(Boolean);
                return show(T('log_h') + '\n' + (l.map(x => `• ${date(x.t)}\n  ${action(x.action)}`).join('\n') || T('no_data')));
            }
            case 'bk': {
                const [r, s] = await Promise.all([releases(), api('admin/suggestions')]);
                const day = new Date().toISOString().slice(0, 10), f = new FormData();
                f.append('chat_id', String(chat));
                f.append('document', new Blob([JSON.stringify({ date: new Date().toISOString(), releases: r.releases, suggestions: s }, null, 2)], { type: 'application/json' }), `zest-backup-${day}.json`);
                f.append('caption', T('backup_caption'));
                const x = await tgCall(env, 'sendDocument', f);
                if (!x.ok)
                    throw new Error(T('backup_fail'));
                return;
            }
            default: return menu();
        }
    }
    async function reply(tag) {
        const [a, id, field] = tag.split(':'), text = (update.message.text || '').trim();
        if (a === 'logch')
            return setLogChat(update.message, text);
        if (a === 'x5c' || a === 'x5u' || a === 'x5i')
            return x5Reply({ env, send, HOME }, a, text, update);
        if (!text)
            return send(T('text_only'));
        const orEmpty = text === '-' ? '' : text;
        if (a === 'new') {
            const r = parseRelease(text);
            if (!r.name || !/^https:\/\//.test(r.url)) {
                await send(T('new_need'), []);
                return askNew();
            }
            // the first line is a header: the "ny" button reads everything after it
            const full = `${T('preview_new')}\n${r.name}\n${r.info || '-'}\n${r.url}\n${r.changelog || '-'}`;
            if (full.length > 4096)
                return send(T('too_long2'));
            return send(full, [[['✅ ' + T('publish_b'), 'ny'], ['✖️ ' + T('cancel_b'), 'x']]]);
        }
        if (a === 'edit' && Object.hasOwn(FIELD_KEYS, field)) {
            const r = await release(id), body = { name: r.name, info: r.info || '', url: r.url, changelog: r.changelog || '' };
            body[field] = orEmpty;
            await api('admin/releases/' + id, 'PUT', body);
            return send(T('saved'), [[['👁️ ' + T('view_release'), 'r:' + id], ...HOME]]);
        }
        if (a === 'announce') {
            if (text.length > 80)
                return send(T('ann_len', { n: text.length }), [[['✏️ ' + T('retry_b'), 'an'], ...HOME]]);
            await send(T('ann_preview'), []);
            return preview(text, 'ay');
        }
        if (a === 'post') {
            await send(T('post_preview'), []);
            return preview(toMarkup(update.message).trim(), 'py');
        }
        if ((a === 'ww' || a === 'wr') && isLang(id)) {
            if (a === 'ww') {
                if (orEmpty.length > 800)
                    return send(T('too_long2'));
                const w = await getWel(env), texts = { ...w.texts };
                if (orEmpty)
                    texts[id] = orEmpty;
                else
                    delete texts[id];
                await env.ZEST.put('bot:welcome', JSON.stringify({ ...w, texts }));
            }
            else {
                if (orEmpty.length > 3500)
                    return send(T('too_long2'));
                if (orEmpty)
                    await env.ZEST.put('bot:rules:' + id, orEmpty);
                else {
                    await env.ZEST.delete('bot:rules:' + id);
                    if (id === 'ar')
                        await env.ZEST.delete('bot:rules');
                }
            }
            await send(T('saved'), [[[T('wc_b_p'), 'wp:' + id], ['⬅️ ' + T('back'), 'wc2:' + id]], HOME]);
            return;
        }
        if (a === 'prize') {
            const f = await cfgGet(env, 'bot:fun', FN_DEF);
            await cfgSet(env, 'bot:fun', { ...f, prize: text.slice(0, 200) });
            return funView('✅ Prize saved.\n\n');
        }
        if (a === 'tk')
            return send(await answerTicket(env, +id, text.slice(0, 3000)), [[['💬 Support', 'su']], HOME]);
        if (a === 'banner')
            return saveSite({ banner: orEmpty });
        if (a === 'channel')
            return saveSite({ channel: orEmpty });
        if (a === 'member') {
            const r = await api('admin/team', 'POST', { name: text });
            return send(T('member_pw', { t: r.token }), [[['🧹 ' + T('clear_msg'), 'del']], HOME]);
        }
        return menu();
    }
    try {
        if (q)
            await tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id });
        if (!env.ADMIN_PASSWORD)
            return await send(T('no_pw'), []);
        if (q)
            return await button(String(q.data || ''));
        const text = (msg.text || '').trim(), from = msg.reply_to_message;
        if (/^\/cancel\b/.test(text))
            return await send(T('canceled'));
        // only questions written by this bot count
        const tag = from?.from?.is_bot && String(from.from.id) === env.TG_TOKEN.split(':')[0] && from.text?.match(/\[([\w:-]+)\]$/);
        if (tag && !text.startsWith('/'))
            return await reply(tag[1]);
        const cmd = text.split(/[\s@]/)[0];
        // opening the menu also repairs the buttons if Telegram was left on messages only
        if (cmd === '/start' || cmd === '/menu') {
            const err = await armWebhook(env, origin);
            if (err)
                await send(T('webhook_warn', { e: err }), []);
        }
        if (cmd === '/start')
            return await welcome();
        if (cmd === '/lang')
            return await langPicker();
        if (cmd === '/stats')
            return await stats();
        // /help: every command of the owner bot with its one-line description, in the chosen language
        if (cmd === '/help')
            return await send(['/start', '/help', ...commandsFor(L).map((c) => '/' + c.command + ' — ' + c.description)].filter((x, i, a) => a.indexOf(x) === i).join('\n'), []);
        if (cmd === '/latest') {
            const r = (await releases()).releases.sort((a, b) => b.date - a.date)[0];
            return r ? await details(r.id) : await send(T('rel_none'));
        }
        if (cmd === '/new')
            return await askNew();
        return await menu();
    }
    catch (e) {
        await send('❌ ' + (e.message || T('err')));
    }
}
