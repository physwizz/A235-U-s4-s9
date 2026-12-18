// Quiz game, daily question, member of the week, monthly gift, reactions
import { hEsc, isGroupChat } from './group-shared.js';
import { groupSay, ownerSay } from './guard.js';
import { mention } from './moderation.js';
import { isChatAdmin } from './notes.js';
import { shortName } from './points.js';
import { BOARD_CD, WK_DEF, cairo, cfgGet, dayRecs, dayStr, medals, sleep, statBuf, sumRecs } from './stats-shared.js';
import { isOwner, tgCall } from './telegram.js';

// ---------- 7) games & rewards (English): daily question, quiz game, member of the week, monthly gift, reactions ----------
// Switches are in the bot menu (🎲 Games & rewards).
// KV: bot:fun (settings)  bot:funstate (what was already posted)  bot:quizq (your questions)
//     quiz:<chat>:<id> (open question, 2 days)  qgame:<chat> (running game)  rx:<chat>:<date> (reactions per message, 8 days)
export const FN_DEF = { daily: false, game: true, mow: false, gift: false, react: true, hour: 19, prize: 'a special title or a shout-out in the channel' };
export const FN_ITEMS = [['daily', '❓ Daily question'], ['game', '🎮 Quiz game (/quiz)'], ['mow', '👑 Member of the week'], ['gift', '🎁 Monthly gift draw'], ['react', '❤️ Reaction ranking']];
export const QZ_CMDS = ['quiz', 'endquiz', 'quiztop', 'addq', 'questions', 'delq'];
// [question, right answer, wrong, wrong, wrong]
export const QUIZ = [
    ['Which tool opens a shell on a running Android device from a PC?', 'ADB', 'Odin', 'Magisk', 'TWRP'],
    ['In which mode do you flash images with the fastboot tool?', 'Bootloader / fastboot mode', 'Safe mode', 'Airplane mode', 'Guest mode'],
    ['Which Windows tool is commonly used to flash Samsung firmware?', 'Odin', 'Mi Flash', 'SP Flash Tool', 'iTunes'],
    ['What does APK stand for?', 'Android Package Kit', 'Android Program Key', 'Application Process Kernel', 'Android Phone Kit'],
    ['Android is built on which kernel?', 'Linux', 'Windows NT', 'XNU', 'MINIX'],
    ['What does OTA mean in "OTA update"?', 'Over-The-Air', 'On-The-App', 'Open Terminal Access', 'Over-The-Android'],
    ['Which partition holds user apps and their data?', 'data', 'system', 'boot', 'vendor'],
    ['What usually happens to user data when you unlock the bootloader?', 'It is wiped', 'It is backed up for you', 'It moves to the SD card', 'Nothing at all'],
    ['Which tool is known for systemless root?', 'Magisk', 'Odin', 'Gradle', 'scrcpy'],
    ['What is TWRP?', 'A custom recovery', 'A launcher', 'A file system', 'A web browser'],
    ['Which command lists the devices connected through ADB?', 'adb devices', 'adb list', 'adb show', 'adb scan'],
    ['Which command reboots a phone into recovery?', 'adb reboot recovery', 'adb recovery start', 'adb boot twrp', 'adb start recovery'],
    ['What does AOSP stand for?', 'Android Open Source Project', 'Android Official System Package', 'Advanced OS Platform', 'App Open Store Protocol'],
    ['Which Android runtime replaced Dalvik?', 'ART', 'JVM', 'V8', 'LLVM'],
    ['What is Samsung\'s Android interface called?', 'One UI', 'MIUI', 'OxygenOS', 'ColorOS'],
    ['Which format do developers upload for new apps on Google Play?', 'AAB', 'IPA', 'MSI', 'JAR'],
    ['What does GSI stand for?', 'Generic System Image', 'Google System Installer', 'Global Software Index', 'Graphic System Interface'],
    ['Which feature keeps two sets of partitions for seamless updates?', 'A/B partitions', 'RAID', 'Swap space', 'Safe mode'],
    ['Which command shows the Android system log?', 'adb logcat', 'adb logs', 'adb history', 'adb console'],
    ['Which SELinux mode only logs violations and does not block them?', 'Permissive', 'Enforcing', 'Disabled', 'Strict'],
    ['Which partition contains the Linux kernel on most Android phones?', 'boot', 'cache', 'data', 'metadata'],
    ['What did Project Treble separate from the Android framework?', 'The vendor implementation', 'The user photos', 'The Play Store', 'The SIM card'],
    ['Which file declares an app\'s permissions and components?', 'AndroidManifest.xml', 'build.gradle', 'strings.xml', 'proguard.pro'],
    ['Which language does Google recommend first for Android apps?', 'Kotlin', 'Swift', 'Dart', 'Ruby'],
    ['What does an IMEI number identify?', 'The mobile device', 'The SIM subscriber', 'The Wi-Fi network', 'The Google account'],
    ['What do you tap seven times to enable Developer options?', 'Build number', 'Model name', 'IMEI', 'Storage'],
    ['Which setting must be on to use ADB over a cable?', 'USB debugging', 'USB tethering', 'Safe mode', 'NFC'],
    ['Which developer option is needed before unlocking many bootloaders?', 'OEM unlocking', 'Force RTL layout', 'Stay awake', 'Show taps'],
    ['SM-A235F is a model of which phone?', 'Galaxy A23', 'Galaxy S23', 'Galaxy A32', 'Galaxy M23'],
    ['What was the dessert codename of Android 13?', 'Tiramisu', 'Snow Cone', 'Upside Down Cake', 'Red Velvet Cake'],
    ['What was the dessert codename of Android 14?', 'Upside Down Cake', 'Tiramisu', 'Vanilla Ice Cream', 'Quince Tart'],
    ['What does zRAM do?', 'Compresses memory inside RAM', 'Overclocks the GPU', 'Encrypts the SD card', 'Cools the battery'],
    ['Which command flashes a boot image?', 'fastboot flash boot boot.img', 'adb flash boot.img', 'fastboot push boot', 'adb install boot.img'],
    ['Which command installs an APK from a PC?', 'adb install app.apk', 'adb setup app.apk', 'fastboot install app.apk', 'adb run app.apk'],
    ['Which executable format does Android Runtime load from an APK?', 'DEX', 'EXE', 'DMG', 'MSI']
];
const rnd = n => { const a = new Uint32Array(1); crypto.getRandomValues(a); return a[0] % n; };
const shuffle = a => { a = [...a]; for (let i = a.length - 1; i > 0; i--) {
    const j = rnd(i + 1);
    [a[i], a[j]] = [a[j], a[i]];
} return a; };
export const ownQuestions = async (env) => (await env.ZEST.get('bot:quizq', 'json'))?.list || [];
const allQuestions = async (env) => [...await ownQuestions(env), ...QUIZ];
const QHEAD = '❓ <b>Daily Android question</b>';
async function postQuestion(env, chat, id, q, head, game) {
    const opts = shuffle(q.slice(1)), ok = opts.indexOf(q[1]);
    const r = await tgCall(env, 'sendMessage', { chat_id: chat, parse_mode: 'HTML', text: `${head}\n\n${hEsc(q[0])}\n\nThe first correct answer wins 1 point. One try each.`,
        reply_markup: { inline_keyboard: opts.map((o, i) => [{ text: o, callback_data: `qz:${id}:${i}` }]) } });
    if (r.ok)
        await env.ZEST.put(`quiz:${chat}:${id}`, JSON.stringify({ q: q[0], opts, ok, head, tried: [], game }), { expirationTtl: 172800 });
    return !!r.ok;
}
const WON = new Map(), TRIED = new Set();
const standings = wins => Object.values(wins).sort((a, b) => b[0] - a[0]).slice(0, 10).map((x, i) => `${medals[i] || (i + 1) + '.'} ${hEsc(x[1])} — ${x[0]}`).join('\n') || 'No correct answers.';
async function endGame(env, chat, game) {
    await env.ZEST.delete('qgame:' + chat);
    await groupSay(env, chat, `🏁 <b>Quiz finished</b>\n\n${standings(game.wins)}`);
}
async function nextGameQuestion(env, chat, game) {
    const bank = await allQuestions(env), free = bank.map((_, i) => i).filter(i => !game.used.includes(i));
    if (game.no >= game.total || !free.length)
        return endGame(env, chat, game);
    const i = free[rnd(free.length)], id = 'g' + Date.now().toString(36) + rnd(1000);
    game.no++;
    game.used.push(i);
    if (await postQuestion(env, chat, id, bank[i], `🎮 <b>Quiz ${game.no}/${game.total}</b>`, game))
        await env.ZEST.put('qgame:' + chat, id, { expirationTtl: 172800 });
}
export async function quizAnswer(env, q) {
    const reply = text => tgCall(env, 'answerCallbackQuery', { callback_query_id: q.id, text, show_alert: true });
    const chat = q.message?.chat, [, id, n] = String(q.data).split(':');
    if (!isGroupChat(chat) || !q.from)
        return reply('Not available.');
    const key = `quiz:${chat.id}:${id}`, rec = await env.ZEST.get(key, 'json'), uid = q.from.id, mine = key + ':' + uid;
    if (!rec)
        return reply('This question is closed.');
    if (rec.by || WON.has(key))
        return reply('Already solved by ' + (rec.by || WON.get(key)) + '.');
    if (rec.tried.includes(uid) || TRIED.has(mine))
        return reply('You already tried this one.');
    if (+n !== rec.ok) {
        if (TRIED.size > 5000)
            TRIED.clear();
        TRIED.add(mine);
        rec.tried.push(uid);
        if (!WON.has(key))
            await env.ZEST.put(key, JSON.stringify(rec), { expirationTtl: 172800 });
        return reply('❌ Wrong answer. One try per question.');
    }
    const name = shortName(q.from);
    if (WON.size > 500)
        WON.clear();
    WON.set(key, name);
    rec.by = name;
    await env.ZEST.put(key, JSON.stringify(rec), { expirationTtl: 172800 });
    await reply('✅ Correct! +1 point');
    await tgCall(env, 'editMessageText', { chat_id: chat.id, message_id: q.message.message_id, parse_mode: 'HTML', text: `${rec.head}\n\n${hEsc(rec.q)}\n\n✅ ${hEsc(rec.opts[rec.ok])}\n🏆 First: ${mention(q.from)} (+1)` });
    const b = statBuf(`st:${chat.id}:${cairo().date}`), w = b.q || (b.q = {}), u = String(uid);
    w[u] = [(w[u]?.[0] || 0) + 1, name];
    await (await import('./stats.js')).flushStats(env);
    const game = rec.game;
    if (game && await env.ZEST.get('qgame:' + chat.id)) {
        game.wins[u] = [(game.wins[u]?.[0] || 0) + 1, name];
        await nextGameQuestion(env, chat.id, game);
    }
}
export const quizTopLines = (at, n) => Object.values(at?.u || {}).filter(e => e[2]?.q).sort((a, b) => b[2].q - a[2].q).slice(0, n).map((e, i) => `${medals[i] || (i + 1) + '.'} ${e[1]} — ${e[2].q}`);
export async function quizCommand(env, u, m, c) {
    const chat = m.chat;
    const say = text => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', disable_notification: true, link_preview_options: { is_disabled: true }, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true } });
    if (['addq', 'questions', 'delq'].includes(c.c)) { // owner only, private chat
        if (!await isOwner(u, env))
            return;
        const list = await ownQuestions(env);
        if (c.c === 'questions')
            return void await say(`❓ Your questions (${list.length}), plus ${QUIZ.length} built in.\n` + (list.map((x, i) => `${i + 1}. ${hEsc(x[0].slice(0, 60))}`).join('\n') || 'Add one with /addq'));
        if (c.c === 'delq') {
            const i = +c.a - 1;
            if (!list[i])
                return void await say('ℹ️ Send /delq and the number from /questions.');
            list.splice(i, 1);
        }
        else {
            const x = c.a.split('|').map(v => v.trim()).filter(Boolean);
            if (x.length < 3 || x.length > 5 || x[0].length > 300 || x.slice(1).some(v => v.length > 60) || new Set(x.slice(1)).size !== x.length - 1)
                return void await say('ℹ️ Format: <code>/addq Question | right answer | wrong | wrong</code>\n1 to 3 wrong answers, each different, up to 60 characters.');
            if (list.length >= 100)
                return void await say('❌ The list is full (100).');
            list.push(x);
        }
        await env.ZEST.put('bot:quizq', JSON.stringify({ list }));
        return void await say(`✅ Saved. Your questions: ${list.length}`);
    }
    if (!isGroupChat(chat))
        return;
    const f = await cfgGet(env, 'bot:fun', FN_DEF);
    if (c.c === 'quiztop') {
        const k = chat.id + ':quiztop';
        if (Date.now() - (BOARD_CD.get(k) || 0) < 20000)
            return;
        BOARD_CD.set(k, Date.now());
        const rows = quizTopLines(await env.ZEST.get('at:' + chat.id, 'json'), 10);
        return void await say('🧠 <b>Quiz leaderboard</b>\n\n' + (rows.map(hEsc).join('\n') || 'No points yet.'));
    }
    if (!await isChatAdmin(u, env, m))
        return;
    const cur = await env.ZEST.get('qgame:' + chat.id);
    if (c.c === 'endquiz') {
        const rec = cur && await env.ZEST.get(`quiz:${chat.id}:${cur}`, 'json');
        if (!rec?.game)
            return void await say('ℹ️ No quiz is running.');
        const game = rec.game;
        await env.ZEST.delete(`quiz:${chat.id}:${cur}`);
        return void await endGame(env, chat.id, game);
    }
    if (!f.game)
        return;
    if (cur && await env.ZEST.get(`quiz:${chat.id}:${cur}`))
        return void await say('ℹ️ A quiz is already running. /endquiz stops it.');
    const total = Math.max(1, Math.min(10, parseInt(c.a, 10) || 5));
    await nextGameQuestion(env, chat.id, { no: 0, total, used: [], wins: {} });
}
// ----- reactions: counted in memory, saved about every 20 s -----
const RX = new Map();
let rxTimer = false;
export async function reactUpdate(u, env, ctx) {
    const r = u.message_reaction;
    if (!r || !isGroupChat(r.chat))
        return;
    if (!(await cfgGet(env, 'bot:fun', FN_DEF)).react)
        return;
    const d = (r.new_reaction?.length || 0) - (r.old_reaction?.length || 0);
    if (!d)
        return;
    const key = `rx:${r.chat.id}:${cairo().date}`;
    let b = RX.get(key);
    if (!b) {
        b = {};
        RX.set(key, b);
    }
    b[r.message_id] = (b[r.message_id] || 0) + d;
    if (!rxTimer) {
        rxTimer = true;
        ctx.waitUntil(sleep(20000).then(() => flushReacts(env)).catch(() => { }));
    }
}
export async function flushReacts(env) {
    rxTimer = false;
    const items = [...RX.entries()];
    RX.clear();
    for (const [key, b] of items) {
        const all = await env.ZEST.get(key, 'json') || {};
        for (const [id, n] of Object.entries(b))
            all[id] = (all[id] || 0) + n;
        const top = Object.entries(all).filter(x => x[1]).sort((x, y) => y[1] - x[1]).slice(0, 500);
        await env.ZEST.put(key, JSON.stringify(Object.fromEntries(top)), { expirationTtl: 8 * 86400 });
    }
}
export async function reactLines(env, chat) {
    if (!(await cfgGet(env, 'bot:fun', FN_DEF)).react)
        return [];
    const days = await Promise.all([0, 1, 2, 3, 4, 5, 6].map(i => env.ZEST.get(`rx:${chat}:${dayStr(i)}`, 'json'))), sum = {};
    for (const d of days)
        for (const [id, n] of Object.entries(d || {}))
            sum[id] = (sum[id] || 0) + n;
    const link = id => `https://t.me/c/${String(chat).replace(/^-100/, '')}/${id}`;
    return Object.entries(sum).filter(x => x[1] > 0).sort((a, b) => b[1] - a[1]).slice(0, 3).map(([id, n], i) => `${medals[i]} ${n} reaction${n === 1 ? '' : 's'}: ${link(id)}`);
}
// ----- member of the week and monthly gift (admins and the owner are left out) -----
async function topMembers(env, chat, days, n) {
    const r = await tgCall(env, 'getChatAdministrators', { chat_id: chat });
    if (!r.ok)
        return [];
    const skip = new Set(r.result.map(x => String(x.user.id)));
    if (env.TG_OWNER)
        skip.add(String(env.TG_OWNER).trim());
    const s = sumRecs(await dayRecs(env, chat, 0, days));
    return Object.entries(s.u).filter(([id, v]) => v[0] && !skip.has(id)).sort((a, b) => b[1][0] - a[1][0]).slice(0, n).map(([id, [count, name]]) => ({ id, count, name }));
}
const winnerLink = x => mention({ id: x.id, first_name: x.name });
export const groupIds = async (env) => (await env.ZEST.list({ prefix: 'grp:' })).keys.map(k => +k.name.slice(4));
export async function postDaily(env) {
    const st = await env.ZEST.get('bot:funstate', 'json') || {}, bank = await allQuestions(env), qn = st.qn || 0, date = cairo().date;
    await env.ZEST.put('bot:funstate', JSON.stringify({ ...st, q: date, qn: qn + 1 }));
    let sent = 0;
    for (const g of await groupIds(env))
        if (await postQuestion(env, g, 'd' + date.replace(/-/g, '') + qn, bank[qn % bank.length], QHEAD))
            sent++;
    return sent;
}
export async function postMow(env) {
    let sent = 0;
    for (const g of await groupIds(env)) {
        const [x] = await topMembers(env, g, 7, 1);
        if (!x)
            continue;
        if ((await groupSay(env, g, `👑 <b>Member of the week</b>\n\n${winnerLink(x)} with ${x.count} messages. Well done!`)).ok)
            sent++;
    }
    return sent;
}
export async function drawGift(env) {
    const f = await cfgGet(env, 'bot:fun', FN_DEF);
    let sent = 0;
    for (const g of await groupIds(env)) {
        const top = await topMembers(env, g, 28, 10);
        if (!top.length)
            continue;
        const x = top[rnd(top.length)];
        const r = await groupSay(env, g, `🎁 <b>Monthly gift</b>\n\nOne of the ${top.length} most active members was picked at random: ${winnerLink(x)}!\nPrize: ${hEsc(f.prize)}`);
        if (!r.ok)
            continue;
        sent++;
        await ownerSay(env, `🎁 Gift winner: ${winnerLink(x)} <code>${x.id}</code>\nPrize to hand over: ${hEsc(f.prize)}`);
    }
    return sent;
}
// hourly cron (Cairo time)
export async function funTick(env) {
    if (!env.TG_TOKEN)
        return;
    const f = await cfgGet(env, 'bot:fun', FN_DEF), c = cairo(), month = c.date.slice(0, 7);
    const state = async () => await env.ZEST.get('bot:funstate', 'json') || {};
    const mark = async (v) => env.ZEST.put('bot:funstate', JSON.stringify({ ...await state(), ...v }));
    if (f.daily && c.hour >= f.hour && (await state()).q !== c.date)
        await postDaily(env);
    const w = await cfgGet(env, 'bot:weekly', WK_DEF);
    if (f.mow && c.wd === w.day && c.hour >= 20 && (await state()).mow !== c.date) {
        await mark({ mow: c.date });
        await postMow(env);
    }
    if (f.gift && +c.date.slice(8) <= 3 && c.hour >= 18 && (await state()).gift !== month) {
        await mark({ gift: month });
        await drawGift(env);
    }
}
