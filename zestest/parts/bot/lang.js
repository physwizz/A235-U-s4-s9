// Bot languages: texts for the 10 languages + t() helper

// worker3 (single file): bot language texts + Telegram bot + worker entry
// ===== bot languages =====
// Telegram bot languages: the same 10 as the website and the admin panel.
// The chosen language is saved in KV ("bot:lang"); English if nothing is saved.
// The texts live in lang/<code>.js (one file per language, the same keys in each); t() falls back to Arabic for a missing key.
// tests/v125.test.mjs checks that every language has every key and the same {placeholders}.
import ar from './lang/ar.js';
import en from './lang/en.js';
import id from './lang/id.js';
import fa from './lang/fa.js';
import de from './lang/de.js';
import vi from './lang/vi.js';
import hi from './lang/hi.js';
import es from './lang/es.js';
import pt from './lang/pt.js';
import zh from './lang/zh.js';

export const LANGS = ['ar', 'en', 'id', 'fa', 'de', 'vi', 'hi', 'es', 'pt', 'zh'];
export const NAMES = { ar: 'العربية', en: 'English', id: 'Indonesia', fa: 'فارسی', de: 'Deutsch', vi: 'Tiếng Việt', hi: 'हिन्दी', es: 'Español', pt: 'Português', zh: '中文' };
export const LOCALE = { ar: 'ar-EG', en: 'en-GB', id: 'id-ID', fa: 'fa-IR', de: 'de-DE', vi: 'vi-VN', hi: 'hi-IN', es: 'es-ES', pt: 'pt-BR', zh: 'zh-CN' };
export const isLang = l => LANGS.includes(l);
const T = { ar, en, id, fa, de, vi, hi, es, pt, zh };
export function t(l, k, v) {
    const own = (o) => (o && Object.hasOwn(o, k) ? o[k] : undefined);
    const s = own(T[l]) ?? own(T.ar);
    if (s === undefined)
        return k;
    return s.replace(/\{(\w+)\}/g, (m, n) => v && n in v ? String(v[n]) : m);
}
// the Worker writes these error texts in Arabic: map the known ones to a key
export const ERRS = { 'اسم القناة مش محفوظ': 'no_channel', 'TG_TOKEN ناقص': 'no_token', 'الرسالة فاضية': 'empty_msg' };
// the activity log is stored in Arabic: translate the known prefixes
export const LOGS = [['تعديل إعدادات الموقع', 'log_site'], ['إشعار مخصص: ', 'log_announce'], ['نشر في القناة: ', 'log_publish'], ['عضو جديد: ', 'log_member'], ['حذف عضو', 'log_delmember']];
export const commandsFor = l => [['help', 'cmd_help'], ['menu', 'cmd_menu'], ['new', 'cmd_new'], ['stats', 'cmd_stats'], ['latest', 'cmd_latest'], ['lang', 'cmd_lang'], ['rules', 'cmd_rules'], ['save', 'cmd_save'], ['notes', 'cmd_notes'], ['clear', 'cmd_clear'], ['cancel', 'cmd_cancel']].map(([command, k]) => ({ command, description: t(l, k) })).concat([{ command: 'ticket', description: 'Open a support ticket' }, { command: 'feedback', description: 'Send anonymous feedback' }]);
