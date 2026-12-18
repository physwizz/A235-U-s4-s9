// Shared moderation policy and target helpers; independent of warning persistence.
import { hEsc } from './group-shared.js';
import { tgCall } from './telegram.js';
// steps = minutes of mute for warning 1, 2, ... before the limit (default: 1st = 1 hour, 2nd = 12 hours, 3rd = the action = ban)
export const WN_DEF = { limit: 3, action: 'ban', mins: 60, steps: [60, 720] };
export function durText(sec) {
    if (!sec)
        return 'until unmuted';
    const d = [[604800, 'week'], [86400, 'day'], [3600, 'hour'], [60, 'minute']].find(x => sec >= x[0]);
    const n = Math.round(sec / d[0]);
    return n + ' ' + d[1] + (n === 1 ? '' : 's');
}
export const parseDur = s => { const x = /^(\d+)\s*([mhdw])$/i.exec(s || ''); return x ? +x[1] * { m: 60, h: 3600, d: 86400, w: 604800 }[x[2].toLowerCase()] : 0; };
export const NO_PERMS = { can_send_messages: false, can_send_audios: false, can_send_documents: false, can_send_photos: false, can_send_videos: false, can_send_video_notes: false, can_send_voice_notes: false, can_send_polls: false, can_send_other_messages: false, can_add_web_page_previews: false };
export const ALL_PERMS = { can_send_messages: true, can_send_audios: true, can_send_documents: true, can_send_photos: true, can_send_videos: true, can_send_video_notes: true, can_send_voice_notes: true, can_send_polls: true, can_send_other_messages: true, can_add_web_page_previews: true };
export const mention = x => `<a href="tg://user?id=${x.id}">${hEsc([x.first_name, x.last_name].filter(Boolean).join(' ').trim() || (x.username ? '@' + x.username : 'User'))}</a>`;
// who is the command about? reply > text mention > numeric ID. Returns {user, rest} where rest is the text left over (duration / reason).
export async function modTarget(env, m, c) {
    const rep = m.reply_to_message;
    if (rep?.from && !rep.sender_chat && !rep.from.is_bot)
        return { user: rep.from, rest: c.a };
    const ent = (m.entities || []).find(e => e.type === 'text_mention' && e.user);
    if (ent)
        return { user: ent.user, rest: c.a.replace((m.text || '').substr(ent.offset, ent.length), '').trim() };
    const id = /^(\d{5,})\b\s*([\s\S]*)$/.exec(c.a);
    if (id) {
        const r = await tgCall(env, 'getChatMember', { chat_id: m.chat.id, user_id: +id[1] });
        if (r.ok && r.result?.user)
            return { user: r.result.user, rest: id[2].trim() };
    }
    return { user: null, rest: c.a };
}
// /warn 3 [extra reason]: a leading number 1-100 is the number of a rule from /rules
export function parseRuleArg(rest) {
    const m = /^#?(\d{1,3})(?=\s|$)\s*([\s\S]*)$/.exec(String(rest || '').trim());
    if (!m)
        return { n: 0, bad: false, rest: String(rest || '').trim() };
    const n = +m[1];
    return n >= 1 && n <= 100 ? { n, bad: false, rest: m[2].trim() } : { n: 0, bad: true, rest: m[2].trim() };
}
// finds line N in the group rules ("1️⃣ text", "2. text", "3) text", "٤- text", "🔟 text"). numbered = the rules have numbered lines at all
export function ruleText(rules, n) {
    const digits = { '٠': 0, '١': 1, '٢': 2, '٣': 3, '٤': 4, '٥': 5, '٦': 6, '٧': 7, '٨': 8, '٩': 9 };
    let numbered = false;
    for (const raw of String(rules || '').split('\n')) {
        const l = raw.replace(/🔟/g, '10').replace(/[\uFE0F\u20E3]/g, '').replace(/[٠-٩]/g, d => digits[d]).trim();
        const m = /^(\d{1,3})\s*[.)\-:–—]?\s+(\S[\s\S]*)$/.exec(l);
        if (!m)
            continue;
        numbered = true;
        if (+m[1] === n)
            return { numbered, text: m[2].trim().slice(0, 160) };
    }
    return { numbered, text: null };
}
