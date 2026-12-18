// Health + failure alerts.
//  - every hourly cron run writes "health:cron"; the backup writes "health:backup"
//  - GET /health (public, no secrets) answers 200 when KV works and the cron ran in the last 3 hours, else 503.
//    Point any uptime monitor at it.
//  - when the cron or the backup fails, one Telegram message per outage (the next one is sent after a success).
import { rlHit, rlReset } from './limiter.js';

export const CRON_STALE_MIN = 180;

export async function tgAlert(env, kind, text) {
    try {
        if (!env.TG_TOKEN) return false;
        if ((await rlHit(env, 'alert:' + kind, 7 * 86400)).count > 1) return false; // already told about this outage
        const chat = await env.ZEST.get('tg:chat');
        if (!chat) return false;
        const r = await fetch(`https://api.telegram.org/bot${env.TG_TOKEN}/sendMessage`, {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ chat_id: chat, text: String(text).slice(0, 400) }),
        });
        return r.ok;
    }
    catch (e) {
        return false;
    }
}

export async function recovered(env, kind) {
    try { await rlReset(env, 'alert:' + kind); } catch (e) { }
}

export async function recordCron(env, ok, now = Date.now()) {
    try {
        if (ok) {
            await env.ZEST.put('health:cron', String(now));
            await recovered(env, 'cron');
        }
    }
    catch (e) { }
}

export async function recordBackup(env, result, now = Date.now()) {
    try {
        if (result && result.skipped === 'no BACKUP binding') return; // feature is off: nothing to report
        const ok = !!result && !result.error;
        await env.ZEST.put('health:backup', JSON.stringify({ at: now, ok }));
        if (ok) await recovered(env, 'backup');
        else await tgAlert(env, 'backup', '⚠️ النسخة الاحتياطية اليومية فشلت. شوف Workers Logs في Cloudflare.');
    }
    catch (e) { }
}

export async function healthReport(env, now = Date.now()) {
    let kv = true, cron = null, backup = null;
    try {
        const t = await env.ZEST.get('health:cron');
        cron = t ? Math.round((now - +t) / 60000) : null;
        backup = await env.ZEST.get('health:backup', 'json');
    }
    catch (e) {
        kv = false;
    }
    const stale = cron !== null && cron > CRON_STALE_MIN;
    return { ok: kv && !stale, kv, cron_age_min: cron, backup: backup ? { ok: !!backup.ok, age_h: Math.round((now - backup.at) / 3600000) } : null };
}

// Settings that work but are weaker than they should be. Reported to the owner on Telegram (once per problem),
// never blocks anything. Set REQUIRE_SECRETS=1 on the Worker to make a missing SESSION_SECRET block the login.
export function configWarnings(env) {
    const w = [];
    if (!env.SESSION_SECRET) w.push('SESSION_SECRET: مش موجود (بيتشتق من ADMIN_PASSWORD)');
    else if (String(env.SESSION_SECRET).length < 32) w.push('SESSION_SECRET: أقصر من 32 حرف');
    if (env.ADMIN_PASSWORD && String(env.ADMIN_PASSWORD).length < 16) w.push('ADMIN_PASSWORD: أقصر من 16 حرف');
    if (env.ALLOW_RAW_AUTH) w.push('ALLOW_RAW_AUTH: شغّال (الباسورد الخام بيتقبل على مسارات الأدمن). شيله أول ما السكريبتات القديمة تخلص');
    if (env.BACKUP && (!env.BACKUP_KEY || String(env.BACKUP_KEY).length < 32)) w.push('BACKUP_KEY: لازم مفتاح مستقل بطول 32 حرفًا على الأقل؛ النسخ الاحتياطية متوقفة بدونه');
    if (env.BACKUP_KEY && String(env.BACKUP_KEY).length < 32) w.push('BACKUP_KEY: أقصر من 32 حرف');
    return w;
}

export async function checkConfig(env) {
    const w = configWarnings(env);
    if (w.length) await tgAlert(env, 'config', '⚠️ إعدادات الأمان محتاجة تحسين:\n• ' + w.join('\n• ') + '\n(شوف README: المتغيرات والـ Secrets)');
    else await recovered(env, 'config');
    return w;
}
