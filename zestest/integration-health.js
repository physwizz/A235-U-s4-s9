// Safe, owner-only inventory of configured integrations and scaling guardrails.
// Reports binding presence/configuration only; it never returns secret values or claims external reachability.
import { SESSION_LIMITS } from './session.js';
import { MAX_BODY } from './guard.js';
import { PUBLIC_PATHS } from './public-cache.js';
import { VERSION } from './version.js';

const entry = (id, label, state, required, detail) => ({ id, label, state, required, detail });

export async function integrationHealth(env, now = Date.now()) {
    let pushReady = false;
    if (env.ZEST) {
        try {
            const current = await env.ZEST.get('vapid:v3', 'json');
            const legacy = current ? null : await env.ZEST.get('vapid:v2', 'json');
            pushReady = !!((current && current.pub && current.jwk_sealed) || (legacy && legacy.pub && legacy.jwk));
        } catch { /* report unavailable without exposing KV errors */ }
    }

    const backupState = !env.BACKUP ? 'optional' : (String(env.BACKUP_KEY || '').length >= 32 ? 'configured' : 'misconfigured');
    const integrations = [
        entry('kv', 'Cloudflare KV', env.ZEST ? 'configured' : 'missing', true, 'التخزين الأساسي للجلسات والبيانات'),
        entry('chat-do', 'Durable Objects – Chat', env.CHAT ? 'configured' : 'missing', true, 'غرف المحادثة والاتصال اللحظي'),
        entry('rate-limit-do', 'Durable Objects – Rate Limiting', env.RL ? 'configured' : 'fallback', false, env.RL ? 'عدادات ذرّية مستقلة' : 'يستخدم النظام عدادات KV الاحتياطية'),
        entry('r2-backup', 'Cloudflare R2 Backup', backupState, false, env.BACKUP ? 'يتطلب مفتاح BACKUP_KEY بطول 32 حرفًا على الأقل' : 'نسخ R2 غير مفعّل في إعدادات Worker'),
        entry('workers-ai', 'Workers AI', env.AI ? 'configured' : 'optional', false, 'ميزات الذكاء الاصطناعي'),
        entry('telegram', 'Telegram Bot API', env.TG_TOKEN ? 'configured' : 'optional', false, 'وجود الرمز مضبوط؛ لم يتم إجراء طلب خارجي'),
        entry('web-push', 'Web Push / VAPID', pushReady ? 'configured' : 'not-initialized', false, 'مفتاح VAPID محفوظ في KV؛ لا تُعرض أي مادة سرية'),
    ];

    return {
        version: VERSION,
        checkedAt: now,
        integrations,
        scaling: {
            workerArchitecture: 'modular-single-worker',
            maxAdminSessions: Math.max(1, Number.parseInt(env.MAX_SESSIONS, 10) || SESSION_LIMITS.MAX_SESSIONS),
            maxRequestBodyBytes: MAX_BODY,
            publicCachedRoutes: PUBLIC_PATHS.length,
            publicCaching: true,
            etagSupport: true,
            boundedAdminPagination: true,
        },
        notes: [
            'الحالة configured تعني وجود binding أو إعداد؛ لا تعني أن المزود الخارجي متاح لحظيًا.',
            'مؤشرات السعة حدود إعدادات وليست اختبار تحميل أو ضمانًا لعدد مستخدمين متزامنين.',
        ],
    };
}
