// Notes like Rose: /save, #name, /get, /notes, /clear
import { getWel, lg } from './group-shared.js';
import { LANGS } from './lang.js';
import { isOwner, tgCall } from './telegram.js';

// ===== notes (like Rose): /save, #name, /get, /notes, /clear =====
// An admin replies to a message with /save name (or sends /save name text). Anyone then sends #name or /get name
// and the bot sends the saved message back (text with formatting, photo, video, file, sticker, voice...).
// Stored per chat in KV as note:<chat id>:<name>. /notes lists them. /clear name deletes one (admins only).
// Answers use the welcome language (see "welcome language"). For #name the bot must be admin in the group.
export const NT = {
    saved: ['✅ اتحفظت النوت «{n}». اكتب #{n} أو /get {n} عشان تجيبها.', '✅ Note “{n}” saved. Send #{n} or /get {n} to get it.', '✅ Catatan “{n}” disimpan. Kirim #{n} atau /get {n} untuk mengambilnya.', '✅ یادداشت «{n}» ذخیره شد. برای دریافت #{n} یا /get {n} را بفرستید.', '✅ Notiz „{n}“ gespeichert. Sende #{n} oder /get {n}, um sie abzurufen.', '✅ Đã lưu ghi chú “{n}”. Gửi #{n} hoặc /get {n} để lấy lại.', '✅ नोट “{n}” सेव हो गया। इसे पाने के लिए #{n} या /get {n} भेजें।', '✅ Nota «{n}» guardada. Envía #{n} o /get {n} para obtenerla.', '✅ Nota “{n}” salva. Envie #{n} ou /get {n} para obtê-la.', '✅ 笔记“{n}”已保存。发送 #{n} 或 /get {n} 即可获取。'],
    gone: ['🗑 اتمسحت النوت «{n}».', '🗑 Note “{n}” deleted.', '🗑 Catatan “{n}” dihapus.', '🗑 یادداشت «{n}» حذف شد.', '🗑 Notiz „{n}“ gelöscht.', '🗑 Đã xóa ghi chú “{n}”.', '🗑 नोट “{n}” हटा दिया गया।', '🗑 Nota «{n}» eliminada.', '🗑 Nota “{n}” excluída.', '🗑 笔记“{n}”已删除。'],
    nf: ['❌ مفيش نوت باسم «{n}».', '❌ There is no note named “{n}”.', '❌ Tidak ada catatan bernama “{n}”.', '❌ یادداشتی با نام «{n}» وجود ندارد.', '❌ Es gibt keine Notiz namens „{n}“.', '❌ Không có ghi chú tên “{n}”.', '❌ “{n}” नाम का कोई नोट नहीं है।', '❌ No hay ninguna nota llamada «{n}».', '❌ Não existe nota chamada “{n}”.', '❌ 没有名为“{n}”的笔记。'],
    usage_save: ['ردّ على رسالة بـ /save اسم_النوت، أو اكتب /save اسم نص_النوت.', 'Reply to a message with /save note_name, or send /save name note text.', 'Balas pesan dengan /save nama_catatan, atau kirim /save nama teks_catatan.', 'به یک پیام با /save نام_یادداشت پاسخ دهید، یا /save نام متن_یادداشت بفرستید.', 'Antworte auf eine Nachricht mit /save Notizname oder sende /save Name Notiztext.', 'Trả lời một tin nhắn bằng /save tên_ghi_chú, hoặc gửi /save tên nội_dung.', 'किसी संदेश के जवाब में /save नोट_नाम भेजें, या /save नाम नोट_का_पाठ लिखें।', 'Responde a un mensaje con /save nombre_de_nota, o envía /save nombre texto_de_la_nota.', 'Responda a uma mensagem com /save nome_da_nota, ou envie /save nome texto_da_nota.', '回复一条消息并发送 /save 笔记名，或发送 /save 笔记名 笔记内容。'],
    usage_name: ['اكتب اسم النوت، مثال: /get اسم', 'Write the note name, e.g. /get name', 'Tulis nama catatan, contoh: /get nama', 'نام یادداشت را بنویسید، مثال: /get نام', 'Schreibe den Notiznamen, z. B. /get name', 'Hãy nhập tên ghi chú, ví dụ: /get tên', 'नोट का नाम लिखें, जैसे: /get नाम', 'Escribe el nombre de la nota, p. ej. /get nombre', 'Escreva o nome da nota, ex.: /get nome', '请输入笔记名，例如：/get 名称'],
    admins: ['⛔ الأمر ده للأدمن بس.', '⛔ This command is for admins only.', '⛔ Perintah ini hanya untuk admin.', '⛔ این دستور فقط برای ادمین‌هاست.', '⛔ Dieser Befehl ist nur für Admins.', '⛔ Lệnh này chỉ dành cho admin.', '⛔ यह कमांड सिर्फ़ एडमिन के लिए है।', '⛔ Este comando es solo para administradores.', '⛔ Este comando é apenas para administradores.', '⛔ 此命令仅限管理员使用。'],
    empty: ['📝 مفيش نوتس محفوظة لسه.', '📝 No notes saved yet.', '📝 Belum ada catatan tersimpan.', '📝 هنوز یادداشتی ذخیره نشده است.', '📝 Noch keine Notizen gespeichert.', '📝 Chưa có ghi chú nào.', '📝 अभी कोई नोट सेव नहीं है।', '📝 Aún no hay notas guardadas.', '📝 Ainda não há notas salvas.', '📝 还没有保存的笔记。'],
    list_h: ['📝 النوتس المحفوظة (اكتب #الاسم):', '📝 Saved notes (send #name):', '📝 Catatan tersimpan (kirim #nama):', '📝 یادداشت‌های ذخیره‌شده (#نام را بفرستید):', '📝 Gespeicherte Notizen (sende #name):', '📝 Ghi chú đã lưu (gửi #tên):', '📝 सेव किए गए नोट (#नाम भेजें):', '📝 Notas guardadas (envía #nombre):', '📝 Notas salvas (envie #nome):', '📝 已保存的笔记（发送 #名称）：'],
    help: ['💡 احفظ: رد على رسالة بـ /save اسم\n🔎 هات نوت: #اسم أو /get اسم\n🗑 امسح: /clear اسم (للأدمن)', '💡 Save: reply to a message with /save name\n🔎 Get: #name or /get name\n🗑 Delete: /clear name (admins)', '💡 Simpan: balas pesan dengan /save nama\n🔎 Ambil: #nama atau /get nama\n🗑 Hapus: /clear nama (admin)', '💡 ذخیره: به پیام با /save نام پاسخ دهید\n🔎 دریافت: #نام یا /get نام\n🗑 حذف: /clear نام (ادمین)', '💡 Speichern: auf Nachricht antworten mit /save Name\n🔎 Abrufen: #name oder /get Name\n🗑 Löschen: /clear Name (Admins)', '💡 Lưu: trả lời tin nhắn bằng /save tên\n🔎 Lấy: #tên hoặc /get tên\n🗑 Xóa: /clear tên (admin)', '💡 सेव: संदेश के जवाब में /save नाम\n🔎 पाएँ: #नाम या /get नाम\n🗑 हटाएँ: /clear नाम (एडमिन)', '💡 Guardar: responde a un mensaje con /save nombre\n🔎 Obtener: #nombre o /get nombre\n🗑 Borrar: /clear nombre (admins)', '💡 Salvar: responda a uma mensagem com /save nome\n🔎 Obter: #nome ou /get nome\n🗑 Excluir: /clear nome (admins)', '💡 保存：回复消息并发送 /save 名称\n🔎 获取：#名称 或 /get 名称\n🗑 删除：/clear 名称（管理员）'],
    limit: ['❌ وصلت للحد الأقصى (100 نوت). امسح واحدة بـ /clear.', '❌ Limit reached (100 notes). Delete one with /clear.', '❌ Batas tercapai (100 catatan). Hapus satu dengan /clear.', '❌ به حداکثر (۱۰۰ یادداشت) رسیدید. یکی را با /clear حذف کنید.', '❌ Limit erreicht (100 Notizen). Lösche eine mit /clear.', '❌ Đã đạt giới hạn (100 ghi chú). Xóa bớt bằng /clear.', '❌ सीमा पूरी हो गई (100 नोट)। /clear से एक हटाएँ।', '❌ Límite alcanzado (100 notas). Elimina una con /clear.', '❌ Limite atingido (100 notas). Exclua uma com /clear.', '❌ 已达上限（100 条）。请用 /clear 删除一些。'],
    unsup: ['❌ نوع الرسالة دي مش مدعوم.', '❌ This message type is not supported.', '❌ Jenis pesan ini tidak didukung.', '❌ این نوع پیام پشتیبانی نمی‌شود.', '❌ Dieser Nachrichtentyp wird nicht unterstützt.', '❌ Loại tin nhắn này không được hỗ trợ.', '❌ यह संदेश प्रकार समर्थित नहीं है।', '❌ Este tipo de mensaje no es compatible.', '❌ Este tipo de mensagem não é suportado.', '❌ 不支持此类消息。'],
    badname: ['❌ الاسم لازم يكون كلمة واحدة (حروف أو أرقام أو _ أو -) لحد 32 حرف.', '❌ The name must be one word (letters, digits, _ or -), up to 32 characters.', '❌ Nama harus satu kata (huruf, angka, _ atau -), maksimal 32 karakter.', '❌ نام باید یک کلمه باشد (حروف، عدد، _ یا -) تا ۳۲ نویسه.', '❌ Der Name muss ein Wort sein (Buchstaben, Ziffern, _ oder -), max. 32 Zeichen.', '❌ Tên phải là một từ (chữ, số, _ hoặc -), tối đa 32 ký tự.', '❌ नाम एक शब्द होना चाहिए (अक्षर, अंक, _ या -), अधिकतम 32 वर्ण।', '❌ El nombre debe ser una palabra (letras, dígitos, _ o -), máx. 32 caracteres.', '❌ O nome deve ser uma palavra (letras, dígitos, _ ou -), até 32 caracteres.', '❌ 名称须为单个词（字母、数字、_ 或 -），最长 32 个字符。'],
};
const ntx = (l, k, v) => (NT[k]?.[LANGS.indexOf(lg(l))] || NT[k]?.[0] || k).replace(/\{(\w+)\}/g, (m, n) => v && n in v ? v[n] : m);
const NOTE_MAX = 100;
const noteName = x => { const n = String(x || '').replace(/^#/, '').toLowerCase(); return /^[\p{L}\p{N}_-]{1,32}$/u.test(n) ? n : ''; };
const NOTE_SEND = { photo: 'sendPhoto', document: 'sendDocument', video: 'sendVideo', animation: 'sendAnimation', audio: 'sendAudio', voice: 'sendVoice', sticker: 'sendSticker', video_note: 'sendVideoNote' };
function noteFrom(m) {
    if (!m)
        return null;
    if (m.text)
        return { t: 'text', text: m.text, ent: m.entities || [] };
    const cap = { cap: m.caption || '', ent: m.caption_entities || [] };
    if (m.photo?.length)
        return { t: 'photo', f: m.photo[m.photo.length - 1].file_id, ...cap };
    for (const k of ['document', 'video', 'animation', 'audio', 'voice', 'sticker', 'video_note'])
        if (m[k]?.file_id)
            return { t: k, f: m[k].file_id, ...cap };
    return null;
}
async function noteSend(env, chat, n, replyTo) {
    const to = { chat_id: chat, ...(replyTo ? { reply_parameters: { message_id: replyTo, allow_sending_without_reply: true } } : {}) };
    if (n.t === 'text')
        return tgCall(env, 'sendMessage', { ...to, text: n.text, entities: n.ent, link_preview_options: { is_disabled: true } });
    const f = n.t === 'photo' ? 'photo' : n.t;
    return tgCall(env, NOTE_SEND[n.t], { ...to, [f]: n.f, ...(n.cap ? { caption: n.cap, caption_entities: n.ent } : {}) });
}
export async function isChatAdmin(u, env, m) {
    if (await isOwner(u, env))
        return true;
    if (m.chat.type === 'private')
        return false;
    if (m.sender_chat?.id === m.chat.id)
        return true; // anonymous admin
    const r = await tgCall(env, 'getChatMember', { chat_id: m.chat.id, user_id: m.from?.id });
    return ['creator', 'administrator'].includes(r.result?.status);
}
export async function notesBot(u, env, m, c) {
    const chat = m.chat, L = lg((await getWel(env)).lang), X = (k, v) => ntx(L, k, v);
    const say = (text, extra) => tgCall(env, 'sendMessage', { chat_id: chat.id, text: text.slice(0, 4096), link_preview_options: { is_disabled: true }, reply_parameters: { message_id: m.message_id, allow_sending_without_reply: true }, ...extra });
    const key = n => `note:${chat.id}:${n}`;
    // #name or /get name: anyone. A reply to someone's message answers that message.
    const fetchNote = async (raw) => {
        const n = noteName(raw);
        if (!n)
            return false;
        const v = await env.ZEST.get(key(n), 'json');
        if (!v)
            return false;
        await noteSend(env, chat.id, v, m.reply_to_message?.message_id || m.message_id);
        return true;
    };
    if (!c) { // plain message starting with #name
        const t = /^#([\p{L}\p{N}_-]{1,32})/u.exec(m.text || '');
        if (t)
            await fetchNote(t[1]);
        return;
    }
    if (c.c === 'get') {
        const raw = c.a.split(/\s+/)[0];
        if (!raw)
            return void await say(X('usage_name'));
        if (!await fetchNote(raw))
            await say(X('nf', { n: raw.replace(/^#/, '').slice(0, 40) }));
        return;
    }
    if (c.c === 'notes' || c.c === 'saved') {
        const names = [];
        let cursor;
        do {
            const r = await env.ZEST.list({ prefix: `note:${chat.id}:`, cursor });
            names.push(...r.keys.map(k => k.name.split(':').slice(2).join(':')));
            cursor = r.list_complete ? null : r.cursor;
        } while (cursor);
        const help = X('help') + '\n\n';
        if (!names.length)
            return void await say(help + X('empty'));
        return void await say(help + X('list_h') + '\n\n' + names.sort().map(n => '#' + n).join('\n'));
    }
    // save / clear: admins only
    if (!await isChatAdmin(u, env, m))
        return void await say(X('admins'));
    if (c.c === 'clear') {
        const n = noteName(c.a.split(/\s+/)[0]);
        if (!n)
            return void await say(X('usage_name'));
        if (!await env.ZEST.get(key(n)))
            return void await say(X('nf', { n }));
        await env.ZEST.delete(key(n));
        return void await say(X('gone', { n }));
    }
    if (c.c === 'save') {
        const [first] = c.a.split(/\s+/), n = noteName(first);
        if (!first)
            return void await say(X('usage_save'));
        if (!n)
            return void await say(X('badname'));
        const inline = c.a.slice(first.length).trim();
        const note = m.reply_to_message ? noteFrom(m.reply_to_message) : inline ? { t: 'text', text: inline.slice(0, 4000), ent: [] } : null;
        if (!note)
            return void await say(m.reply_to_message ? X('unsup') : X('usage_save'));
        if (!await env.ZEST.get(key(n))) {
            const r = await env.ZEST.list({ prefix: `note:${chat.id}:`, limit: NOTE_MAX + 1 });
            if (r.keys.length >= NOTE_MAX)
                return void await say(X('limit'));
        }
        await env.ZEST.put(key(n), JSON.stringify(note));
        return void await say(X('saved', { n }));
    }
}
