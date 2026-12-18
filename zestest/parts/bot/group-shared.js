// Shared group-domain helpers. This module deliberately does not import command handlers.
import { isLang } from './lang.js';
import { tgCall } from './telegram.js';

// ===== group welcome + rules button =====
// New members get a smart welcome (time-aware greeting, mention, rotating text) with a button that opens
// the rules in a private chat with the bot. Owner commands (private chat only):
//   /setrules <text>  /setrules reset   /welcome on|off   /setwelcome <text>  /setwelcome reset   /welcometest
// Anyone can send /rules. Placeholders for /setwelcome: {name} {group} {greeting}
export const hEsc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
// ===== welcome language =====
// The group welcome (and the default rules) can be sent in any of the 10 bot languages.
// Saved as "lang" inside the "bot:welcome" KV value; Arabic if nothing is saved. Change it from the bot menu
// (button «👋 Welcome language») or with /welcomelang <code>.
// g: greetings (night, morning, afternoon, evening, late) • t: 4 texts • v: [one, many] • more: "and N others"
const WL = {
    ar: { g: ['سهران معانا؟ 🌙', 'صباح الخير ☀️', 'يوم جميل 🌤️', 'مساء الخير 🌇', 'مساء النور 🌙'],
        t: ['{g}\n\n{v} {t} يا {n} 🎉\nقبل ما تبدأ، دوس على «القواعد» تحت عشان نفضل متظبطين مع بعض 🤝',
            '{g}\n\nأهلاً {n} 👋\nمبسوطين بيكم في {t}! اقرأ القواعد من الزرار وبعدها اسأل واتكلم براحتك ✨',
            '{g}\n\n{n} {v} الجروب 🚀\n{t} مجتمع بيحب الروم والتجارب الجديدة. شوف القواعد الأول من الزرار 👇',
            '{g}\n\nيا هلا يا {n} 💙\n{v} {t}. القواعد قصيرة وهتفيدك، دوس عليها قبل أي حاجة 📜'],
        v: ['نورت', 'نورتوا'], grp: 'الجروب', fr: 'صديقنا', more: n => ` و${n} غيرهم`, rb: '📜 القواعد', sb: '🌐 موقع Project Zest',
        rules: '📜 قواعد الجروب\n\n1️⃣ احترم كل الأعضاء، ممنوع السب والإهانة.\n2️⃣ ممنوع الإعلانات والروابط من غير إذن الأدمن.\n3️⃣ ممنوع السبام وتكرار الرسائل.\n4️⃣ ابحث قبل ما تسأل، واسأل في الموضوع الصح.\n5️⃣ لما تبلّغ عن مشكلة اكتب موديل جهازك وإصدار الروم.\n6️⃣ ممنوع الكلام في السياسة والدين.\n\nقرار الأدمن نهائي 🤝' },
    en: { g: ['Up late? 🌙', 'Good morning ☀️', 'Good afternoon 🌤️', 'Good evening 🌇', 'Good evening 🌙'],
        t: ['{g}\n\nWelcome to {t}, {n} 🎉\nBefore you start, tap “Rules” below so we all stay on the same page 🤝',
            '{g}\n\nHey {n} 👋\nWe’re happy to have you in {t}! Read the rules from the button, then ask and chat freely ✨',
            '{g}\n\n{n} just joined 🚀\n{t} is a community that loves ROMs and new experiments. Check the rules first from the button 👇',
            '{g}\n\nWelcome aboard, {n} 💙\nYou’re now part of {t}. The rules are short and useful, tap them before anything else 📜'],
        v: ['', ''], grp: 'the group', fr: 'friend', more: n => ` and ${n} more`, rb: '📜 Rules', sb: '🌐 Project Zest website',
        rules: '📜 Group rules\n\n1️⃣ Respect every member. No insults or abuse.\n2️⃣ No ads or links without admin permission.\n3️⃣ No spam or repeated messages.\n4️⃣ Search before you ask, and ask in the right topic.\n5️⃣ When reporting a problem, include your device model and the ROM version.\n6️⃣ No politics or religion.\n\nThe admin’s decision is final 🤝' },
    id: { g: ['Belum tidur? 🌙', 'Selamat pagi ☀️', 'Selamat siang 🌤️', 'Selamat sore 🌇', 'Selamat malam 🌙'],
        t: ['{g}\n\nSelamat datang di {t}, {n} 🎉\nSebelum mulai, tekan «Aturan» di bawah agar kita tetap kompak 🤝',
            '{g}\n\nHai {n} 👋\nSenang kamu bergabung di {t}! Baca aturan lewat tombol, lalu silakan bertanya dan ngobrol ✨',
            '{g}\n\n{n} baru bergabung 🚀\n{t} adalah komunitas pecinta ROM dan eksperimen baru. Lihat aturan dulu lewat tombol 👇',
            '{g}\n\nSelamat bergabung, {n} 💙\nKamu sekarang bagian dari {t}. Aturannya singkat dan berguna, tekan sebelum yang lain 📜'],
        v: ['', ''], grp: 'grup', fr: 'teman', more: n => ` dan ${n} lainnya`, rb: '📜 Aturan', sb: '🌐 Situs Project Zest',
        rules: '📜 Aturan grup\n\n1️⃣ Hormati semua anggota. Dilarang menghina atau mencaci.\n2️⃣ Dilarang iklan dan tautan tanpa izin admin.\n3️⃣ Dilarang spam atau pesan berulang.\n4️⃣ Cari dulu sebelum bertanya, dan bertanya di topik yang tepat.\n5️⃣ Saat melaporkan masalah, tulis model perangkat dan versi ROM.\n6️⃣ Dilarang membahas politik dan agama.\n\nKeputusan admin bersifat final 🤝' },
    fa: { g: ['بیداری؟ 🌙', 'صبح بخیر ☀️', 'ظهر بخیر 🌤️', 'عصر بخیر 🌇', 'شب بخیر 🌙'],
        t: ['{g}\n\n{n} به {t} خوش آمدی 🎉\nقبل از شروع، روی «قوانین» پایین بزن تا همه هماهنگ بمانیم 🤝',
            '{g}\n\nسلام {n} 👋\nخوشحالیم که در {t} هستی! قوانین را از دکمه بخوان و بعد راحت سوال بپرس و گپ بزن ✨',
            '{g}\n\n{n} تازه به جمع ما پیوست 🚀\n{t} جامعه‌ای برای دوستداران رام و تجربه‌های تازه است. اول قوانین را از دکمه ببین 👇',
            '{g}\n\nخوش آمدی {n} 💙\nحالا عضو {t} هستی. قوانین کوتاه و مفیدند، قبل از هر کاری روی آن بزن 📜'],
        v: ['', ''], grp: 'گروه', fr: 'دوست ما', more: n => ` و ${n} نفر دیگر`, rb: '📜 قوانین', sb: '🌐 وب‌سایت Project Zest',
        rules: '📜 قوانین گروه\n\n1️⃣ به همه اعضا احترام بگذارید. توهین و فحاشی ممنوع.\n2️⃣ تبلیغات و لینک بدون اجازه ادمین ممنوع.\n3️⃣ ارسال اسپم و پیام تکراری ممنوع.\n4️⃣ قبل از پرسیدن جستجو کنید و در موضوع درست بپرسید.\n5️⃣ هنگام گزارش مشکل، مدل دستگاه و نسخه رام را بنویسید.\n6️⃣ بحث درباره سیاست و دین ممنوع.\n\nتصمیم ادمین نهایی است 🤝' },
    de: { g: ['Noch wach? 🌙', 'Guten Morgen ☀️', 'Schönen Tag 🌤️', 'Guten Abend 🌇', 'Gute Nacht 🌙'],
        t: ['{g}\n\nWillkommen in {t}, {n} 🎉\nBevor du loslegst, tippe unten auf „Regeln“, damit wir alle auf demselben Stand bleiben 🤝',
            '{g}\n\nHey {n} 👋\nWir freuen uns, dass du in {t} bist! Lies die Regeln über den Button und frag oder chatte dann ganz entspannt ✨',
            '{g}\n\n{n} ist neu dabei 🚀\n{t} ist eine Community für ROMs und neue Experimente. Wirf zuerst einen Blick auf die Regeln 👇',
            '{g}\n\nSchön, dass du da bist, {n} 💙\nDu gehörst jetzt zu {t}. Die Regeln sind kurz und nützlich, tippe sie vor allem anderen an 📜'],
        v: ['', ''], grp: 'die Gruppe', fr: 'Freund', more: n => ` und ${n} weitere`, rb: '📜 Regeln', sb: '🌐 Project Zest Website',
        rules: '📜 Gruppenregeln\n\n1️⃣ Respektiere alle Mitglieder. Keine Beleidigungen.\n2️⃣ Keine Werbung oder Links ohne Erlaubnis des Admins.\n3️⃣ Kein Spam und keine wiederholten Nachrichten.\n4️⃣ Erst suchen, dann fragen, und im passenden Thema.\n5️⃣ Gib bei Problemen dein Gerätemodell und die ROM-Version an.\n6️⃣ Keine Politik und keine Religion.\n\nDie Entscheidung des Admins ist endgültig 🤝' },
    vi: { g: ['Còn thức à? 🌙', 'Chào buổi sáng ☀️', 'Chào buổi trưa 🌤️', 'Chào buổi chiều 🌇', 'Chào buổi tối 🌙'],
        t: ['{g}\n\nChào mừng {n} đến với {t} 🎉\nTrước khi bắt đầu, hãy bấm «Quy tắc» bên dưới để mọi người cùng thống nhất 🤝',
            '{g}\n\nXin chào {n} 👋\nRất vui khi bạn ở {t}! Hãy đọc quy tắc qua nút bấm rồi thoải mái hỏi và trò chuyện ✨',
            '{g}\n\n{n} vừa tham gia 🚀\n{t} là cộng đồng yêu thích ROM và những trải nghiệm mới. Xem quy tắc trước qua nút bên dưới 👇',
            '{g}\n\nChào mừng {n} 💙\nBạn đã là một phần của {t}. Quy tắc ngắn gọn và hữu ích, hãy bấm xem trước tiên 📜'],
        v: ['', ''], grp: 'nhóm', fr: 'bạn', more: n => ` và ${n} người khác`, rb: '📜 Quy tắc', sb: '🌐 Trang web Project Zest',
        rules: '📜 Quy tắc nhóm\n\n1️⃣ Tôn trọng mọi thành viên, không chửi bới hay xúc phạm.\n2️⃣ Không quảng cáo hoặc gửi liên kết khi chưa được admin cho phép.\n3️⃣ Không spam hoặc gửi tin lặp lại.\n4️⃣ Tìm hiểu trước khi hỏi và hỏi đúng chủ đề.\n5️⃣ Khi báo lỗi, ghi rõ mẫu máy và phiên bản ROM.\n6️⃣ Không bàn về chính trị và tôn giáo.\n\nQuyết định của admin là cuối cùng 🤝' },
    hi: { g: ['अभी तक जाग रहे हैं? 🌙', 'सुप्रभात ☀️', 'नमस्कार 🌤️', 'शुभ संध्या 🌇', 'शुभ रात्रि 🌙'],
        t: ['{g}\n\n{t} में आपका स्वागत है, {n} 🎉\nशुरू करने से पहले नीचे «नियम» दबाएँ ताकि हम सब एक साथ रहें 🤝',
            '{g}\n\nनमस्ते {n} 👋\nहमें खुशी है कि आप {t} में हैं! बटन से नियम पढ़ें, फिर बेझिझक पूछें और बातें करें ✨',
            '{g}\n\n{n} अभी जुड़े हैं 🚀\n{t} रोम और नए प्रयोगों को पसंद करने वालों का समुदाय है। पहले बटन से नियम देखें 👇',
            '{g}\n\nस्वागत है {n} 💙\nअब आप {t} का हिस्सा हैं। नियम छोटे और काम के हैं, सबसे पहले उन्हें दबाएँ 📜'],
        v: ['', ''], grp: 'ग्रुप', fr: 'दोस्त', more: n => ` और ${n} अन्य`, rb: '📜 नियम', sb: '🌐 Project Zest वेबसाइट',
        rules: '📜 ग्रुप के नियम\n\n1️⃣ सभी सदस्यों का सम्मान करें, गाली-गलौज और अपमान मना है।\n2️⃣ एडमिन की अनुमति के बिना विज्ञापन और लिंक मना हैं।\n3️⃣ स्पैम और बार-बार संदेश भेजना मना है।\n4️⃣ पूछने से पहले खोजें, और सही विषय में पूछें।\n5️⃣ समस्या बताते समय अपना डिवाइस मॉडल और रोम वर्शन लिखें।\n6️⃣ राजनीति और धर्म पर चर्चा मना है।\n\nएडमिन का फ़ैसला अंतिम है 🤝' },
    es: { g: ['¿Despierto aún? 🌙', 'Buenos días ☀️', 'Buenas tardes 🌤️', 'Buenas tardes 🌇', 'Buenas noches 🌙'],
        t: ['{g}\n\nTe damos la bienvenida a {t}, {n} 🎉\nAntes de empezar, toca «Reglas» abajo para que todos vayamos en la misma dirección 🤝',
            '{g}\n\n¡Hola {n}! 👋\n¡Nos alegra tenerte en {t}! Lee las reglas desde el botón y luego pregunta y charla con calma ✨',
            '{g}\n\n{n} acaba de unirse 🚀\n{t} es una comunidad que ama las ROM y los nuevos experimentos. Mira primero las reglas desde el botón 👇',
            '{g}\n\nBienvenido/a, {n} 💙\nYa eres parte de {t}. Las reglas son cortas y útiles, tócalas antes que nada 📜'],
        v: ['', ''], grp: 'el grupo', fr: 'amigo', more: n => ` y ${n} más`, rb: '📜 Reglas', sb: '🌐 Sitio de Project Zest',
        rules: '📜 Reglas del grupo\n\n1️⃣ Respeta a todos los miembros. Nada de insultos.\n2️⃣ Sin anuncios ni enlaces sin permiso del admin.\n3️⃣ Sin spam ni mensajes repetidos.\n4️⃣ Busca antes de preguntar y pregunta en el tema correcto.\n5️⃣ Al reportar un problema, indica el modelo de tu dispositivo y la versión de la ROM.\n6️⃣ Nada de política ni religión.\n\nLa decisión del admin es definitiva 🤝' },
    pt: { g: ['Ainda acordado? 🌙', 'Bom dia ☀️', 'Boa tarde 🌤️', 'Boa tarde 🌇', 'Boa noite 🌙'],
        t: ['{g}\n\nBoas-vindas ao {t}, {n} 🎉\nAntes de começar, toque em «Regras» abaixo para todos ficarmos alinhados 🤝',
            '{g}\n\nOlá {n} 👋\nQue bom ter você no {t}! Leia as regras pelo botão e depois pergunte e converse à vontade ✨',
            '{g}\n\n{n} acabou de entrar 🚀\nO {t} é uma comunidade que ama ROMs e novos experimentos. Veja primeiro as regras pelo botão 👇',
            '{g}\n\nSeja bem-vindo(a), {n} 💙\nAgora você faz parte do {t}. As regras são curtas e úteis, toque nelas antes de tudo 📜'],
        v: ['', ''], grp: 'grupo', fr: 'amigo', more: n => ` e mais ${n}`, rb: '📜 Regras', sb: '🌐 Site do Project Zest',
        rules: '📜 Regras do grupo\n\n1️⃣ Respeite todos os membros. Sem ofensas ou xingamentos.\n2️⃣ Sem anúncios nem links sem permissão do admin.\n3️⃣ Sem spam nem mensagens repetidas.\n4️⃣ Pesquise antes de perguntar e pergunte no tópico certo.\n5️⃣ Ao relatar um problema, informe o modelo do aparelho e a versão da ROM.\n6️⃣ Sem política nem religião.\n\nA decisão do admin é final 🤝' },
    zh: { g: ['还没睡？🌙', '早上好 ☀️', '下午好 🌤️', '傍晚好 🌇', '晚上好 🌙'],
        t: ['{g}\n\n欢迎 {n} 加入 {t} 🎉\n开始之前，请点下面的“规则”，让大家保持默契 🤝',
            '{g}\n\n你好 {n} 👋\n很高兴你来到 {t}！先点按钮看规则，然后尽情提问和聊天 ✨',
            '{g}\n\n{n} 刚刚加入 🚀\n{t} 是热爱 ROM 和新尝试的社区。请先通过按钮查看规则 👇',
            '{g}\n\n欢迎 {n} 💙\n你现在是 {t} 的一员了。规则简短又实用，请先点开看看 📜'],
        v: ['', ''], grp: '群组', fr: '朋友', more: n => ` 等另外 ${n} 人`, rb: '📜 规则', sb: '🌐 Project Zest 网站',
        rules: '📜 群规\n\n1️⃣ 尊重所有成员，禁止辱骂和攻击。\n2️⃣ 未经管理员允许，禁止广告和链接。\n3️⃣ 禁止刷屏和重复发送消息。\n4️⃣ 提问前先搜索，并在正确的话题下提问。\n5️⃣ 反馈问题时请写明设备型号和 ROM 版本。\n6️⃣ 禁止讨论政治和宗教。\n\n管理员的决定为最终决定 🤝' }
};
export const wlOf = l => WL[isLang(l) ? l : 'ar'];
export const isGroupChat = c => c?.type === 'group' || c?.type === 'supergroup';
export const parseCmd = text => { const m = /^\/(\w+)(?:@(\w+))?(?:\s+([\s\S]*))?$/.exec((text || '').trim()); return m ? { c: m[1].toLowerCase(), bot: m[2] || '', a: (m[3] || '').trim() } : null; };
export async function botName(env) {
    let n = await env.ZEST.get('bot:username');
    if (!n) {
        n = (await tgCall(env, 'getMe', {})).result?.username || '';
        if (n)
            await env.ZEST.put('bot:username', n);
    }
    return n;
}
export const lg = l => isLang(l) ? l : 'ar';
export const welText = (w, l) => w.texts?.[l] || w.text || '';
export async function rulesFor(env, l) {
    const c = await env.ZEST.get('bot:rules:' + l) || (l === 'ar' ? await env.ZEST.get('bot:rules') : '');
    return { text: c || wlOf(l).rules, custom: !!c };
}
export const getRules = async (env) => (await rulesFor(env, lg((await getWel(env)).lang))).text;
export const getWel = async (env) => await env.ZEST.get('bot:welcome', 'json') || { on: true, text: '' };
const cairoHour = () => (+new Date().toLocaleString('en-GB', { timeZone: 'Africa/Cairo', hour: 'numeric', hour12: false })) % 24;
export const greeting = (h, l) => wlOf(l).g[h < 5 ? 0 : h < 12 ? 1 : h < 17 ? 2 : h < 21 ? 3 : 4];
// {g} greeting, {n} mentions, {t} group name, {v} "نورت"/"نورتوا" (Arabic only)
export async function sendWelcome(env, chat, members, replyTo, preview, forceLang) {
    const w = await getWel(env);
    if (!preview && !w.on)
        return;
    const lang = isLang(forceLang) ? forceLang : lg(w.lang), X = wlOf(lang), many = members.length > 1, title = hEsc(chat.title || X.grp);
    const nm = x => hEsc([x.first_name, x.last_name].filter(Boolean).join(' ').trim().slice(0, 40) || X.fr);
    let names = members.slice(0, 5).map(x => `<a href="tg://user?id=${x.id}">${nm(x)}</a>`).join(lang === 'ar' || lang === 'fa' ? '، ' : ', ');
    if (members.length > 5)
        names += X.more(members.length - 5);
    const g = greeting(cairoHour(), lang), v = X.v[many ? 1 : 0];
    const wt = welText(w, lang), tpl = wt ? hEsc(wt).replace(/\{greeting\}/g, '{g}').replace(/\{name\}/g, '{n}').replace(/\{group\}/g, '{t}')
        : X.t[Math.abs((chat.id || 0) + (replyTo || 0)) % X.t.length];
    const text = tpl.replace(/\{g\}/g, g).replace(/\{n\}/g, names).replace(/\{t\}/g, title).replace(/\{v\}/g, v);
    const uname = await botName(env);
    const rows = [[uname ? { text: X.rb, url: `https://t.me/${uname}?start=rules` } : { text: X.rb, callback_data: 'zrules' }]];
    if (env.SITE_URL)
        rows.push([{ text: X.sb, url: env.SITE_URL }]);
    if (!preview) { // keep the group tidy: remove our previous welcome
        const last = await env.ZEST.get('wel:' + chat.id);
        if (last)
            await tgCall(env, 'deleteMessage', { chat_id: chat.id, message_id: +last });
    }
    const r = await tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), parse_mode: 'HTML', disable_notification: true,
        link_preview_options: { is_disabled: true }, reply_markup: { inline_keyboard: rows },
        ...(replyTo && !preview ? { reply_parameters: { message_id: replyTo, allow_sending_without_reply: true } } : {}) });
    if (!preview && r.ok)
        await env.ZEST.put('wel:' + chat.id, String(r.result.message_id), { expirationTtl: 172800 });
}
