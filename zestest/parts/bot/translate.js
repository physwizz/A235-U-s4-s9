// Automatic English translation of channel posts
import { X5_DEF } from './extras.js';
import { hEsc } from './group-shared.js';
import { cfgGet } from './stats-shared.js';
import { when } from './support.js';
import { tgCall } from './telegram.js';

// ---------- 20) automatic English translation of channel posts ----------
// KV: tr:<chat>:<message_id> -> id of the translation message (kept 30 days, so an edited post updates its translation)
const TR_MODELS = ['@cf/google/gemma-4-26b-a4b-it', '@cf/meta/llama-3.3-70b-instruct-fp8-fast', '@cf/zai-org/glm-4.7-flash'];
const TR_SYS = 'You are a professional translator. You translate Telegram channel posts into natural, fluent English (any language and any dialect, including Egyptian and other Arabic dialects, slang and mixed languages). If the post is already written in English, or has nothing to translate (only links, numbers, emoji, code or names), answer exactly SKIP. Otherwise answer with the English translation only. Keep the meaning, tone, emoji, line breaks, numbers, links, @usernames, #hashtags, app names and version numbers. Do not add an intro, notes, quotes or markdown.';
async function aiTranslate(env, text) {
    if (!env.AI)
        throw new Error('no_ai');
    let err;
    for (const model of TR_MODELS) {
        try {
            const r = await env.AI.run(model, { messages: [{ role: 'system', content: TR_SYS }, { role: 'user', content: text.slice(0, 3500) }], max_tokens: 3500, temperature: 0.2 });
            const t = String(typeof r === 'string' ? r : ((r?.response ?? r?.result?.response ?? r?.choices?.[0]?.message?.content) || '')).replace(/<think>[\s\S]*?<\/think>/gi, '').trim();
            if (t)
                return t;
        }
        catch (e) {
            err = e;
        }
    }
    try {
        return await m2mTranslate(env, text);
    }
    catch { }
    throw err || new Error('empty answer');
}
// last resort: Cloudflare's dedicated translation model (about 100 languages). It cannot detect the language, so it is guessed from the script.
const TR_SCRIPTS = [[/[\u3040-\u30FF]/, 'ja'], [/[\uAC00-\uD7AF]/, 'ko'], [/[\u4E00-\u9FFF]/, 'zh'], [/[\u0600-\u06FF]/, 'ar'], [/[\u0400-\u04FF]/, 'ru'], [/[\u0590-\u05FF]/, 'he'], [/[\u0370-\u03FF]/, 'el'], [/[\u0900-\u097F]/, 'hi'], [/[\u0E00-\u0E7F]/, 'th'], [/[\u0980-\u09FF]/, 'bn']];
async function m2mTranslate(env, text) {
    const hit = TR_SCRIPTS.find(([re]) => re.test(text));
    if (!hit)
        throw new Error('no_fallback');
    const out = [];
    for (const l of text.split('\n').slice(0, 60)) {
        if (!/\p{L}/u.test(l)) {
            out.push(l);
            continue;
        }
        const r = await env.AI.run('@cf/meta/m2m100-1.2b', { text: l.slice(0, 900), source_lang: hit[1], target_lang: 'en' });
        const t = String(r?.translated_text || r?.response || '').trim();
        out.push(t || l);
    }
    return out.join('\n');
}
// the same text is translated once: the answer (or SKIP) is kept 7 days under "trc:<hash>", so an edited post that did not change,
// a repeated announcement or a retry costs no AI call. Failures are never cached.
export async function cachedTranslate(env, text) {
    const src = String(text).slice(0, 3500);
    const d = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode('zest-tr:' + src)));
    const key = 'trc:' + [...d.slice(0, 16)].map((x) => x.toString(16).padStart(2, '0')).join('');
    const hit = await env.ZEST.get(key).catch(() => null);
    if (hit)
        return hit;
    const out = await aiTranslate(env, src);
    if (out)
        await env.ZEST.put(key, out, { expirationTtl: 604800 }).catch(() => { });
    return out;
}
export async function trNote(env, p, res) {
    await env.ZEST.put('bot:trs', JSON.stringify({ t: Date.now(), id: String(p?.chat?.id || ''), n: String(p?.chat?.title || p?.chat?.username || '').slice(0, 40), r: res }));
}
export async function trLast(env) {
    const l = await env.ZEST.get('bot:trs', 'json');
    return l ? `🌍 Last channel post seen: ${l.n || l.id} • ${when(l.t)} • ${l.r}` : '🌍 No channel post has reached the bot yet (check: bot is an admin of the channel, then switch translation off and on).';
}
// groups: translate posts the channel forwards into the group, announcements by group admins, and anonymous-admin posts.
// Ordinary members are not translated (it would spam the chat and use up the AI quota).
const TRA = new Map();
export async function transGroup(env, m) {
    const src = (m.text || m.caption || '').trim();
    if (!src || src[0] === '/' || m.new_chat_members || m.left_chat_member)
        return;
    let ok = !!m.is_automatic_forward || (m.sender_chat && m.sender_chat.id === m.chat.id);
    if (!ok && m.from && !m.from.is_bot) {
        const k = m.chat.id + ':' + m.from.id, c = TRA.get(k);
        if (c && Date.now() - c.t < 600000)
            ok = c.ok;
        else {
            const r = await tgCall(env, 'getChatMember', { chat_id: m.chat.id, user_id: m.from.id });
            ok = ['creator', 'administrator'].includes(r.result?.status);
            if (TRA.size > 500)
                TRA.clear();
            TRA.set(k, { t: Date.now(), ok });
        }
    }
    if (ok)
        await transPost(env, m, false);
}
export async function transPost(env, p, edited) {
    const x = await cfgGet(env, 'bot:x5', X5_DEF);
    if (!x.trans || !env.AI || !env.TG_TOKEN || !p?.chat)
        return;
    const src = (p.text || p.caption || '').trim();
    if (!/\p{L}/u.test(src))
        return trNote(env, p, 'skipped: no text');
    let out;
    try {
        out = await cachedTranslate(env, src);
    }
    catch (e) {
        return trNote(env, p, 'AI error: ' + String(e?.message || e).slice(0, 120));
    }
    if (!out || /^skip\W*$/i.test(out))
        return trNote(env, p, 'skipped: already English');
    const text = '🌐 <b>English</b>\n\n' + hEsc(out.slice(0, 3900)), key = 'tr:' + p.chat.id + ':' + p.message_id;
    if (edited) {
        const old = await env.ZEST.get(key);
        if (old) {
            await tgCall(env, 'editMessageText', { chat_id: p.chat.id, message_id: +old, text, parse_mode: 'HTML', link_preview_options: { is_disabled: true } });
            return trNote(env, p, 'translation updated');
        }
    }
    const r = await tgCall(env, 'sendMessage', { chat_id: p.chat.id, text, parse_mode: 'HTML', link_preview_options: { is_disabled: true }, disable_notification: true, reply_parameters: { message_id: p.message_id, allow_sending_without_reply: true } });
    if (r.ok) {
        await env.ZEST.put(key, String(r.result.message_id), { expirationTtl: 2592000 });
        return trNote(env, p, 'translated ✅');
    }
    return trNote(env, p, 'send failed: ' + String(r.description || '').slice(0, 120));
}
