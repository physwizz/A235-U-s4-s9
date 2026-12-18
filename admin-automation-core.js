export const DEFAULT_RULES = Object.freeze({ health: true, storage: true, cron: true, backup: true, audit: true });
export function evaluateOperations({ health, audit = [], rules = DEFAULT_RULES, now = Date.now() }) {
  const findings = [];
  const add = (key, severity, title, detail, action) => findings.push({ key, severity, title, detail, action, at: now });
  if (rules.health && (!health || health.ok !== true)) add('health', 'critical', 'صحة الخدمة تحتاج مراجعة', 'فحص /health لم يؤكد سلامة الخدمة.', 'افتح سجلات Cloudflare Worker وافحص آخر أخطاء التشغيل.');
  if (rules.storage && health && health.kv === false) add('storage', 'critical', 'تخزين KV غير متاح', 'فشل تأكيد اتصال مساحة التخزين.', 'راجع ربط KV وصلاحياته من إعدادات Worker.');
  if (rules.cron) { const age = Number(health?.cron_age_min); if (!Number.isFinite(age) || age > 180) add('cron', 'warning', 'المهمة الدورية متأخرة', Number.isFinite(age) ? `آخر تشغيل منذ ${age} دقيقة.` : 'لا يوجد وقت تشغيل مسجل.', 'راجع Cron Trigger وسجل آخر تنفيذ مجدول.'); }
  if (rules.backup && health) { if (!health.backup) add('backup', 'warning', 'حالة النسخ الاحتياطي غير معروفة', 'لم تصل بيانات حالة النسخ الاحتياطي.', 'تحقق من إعداد BACKUP وبيانات النسخ الاحتياطي في Worker.'); else if (health.backup.ok === false) add('backup', 'critical', 'آخر نسخة احتياطية بها مشكلة', 'فحص النسخ الاحتياطي أبلغ عن فشل.', 'راجع سجل النسخ الاحتياطي قبل محاولة الاستعادة.'); }
  if (rules.audit) { const recent = audit.filter((x) => Number(x.t) >= now - 3600000); const deletes = recent.filter((x) => String(x.m).toUpperCase() === 'DELETE').length; if (deletes >= 5) add('audit', 'warning', 'ارتفاع عمليات الحذف', `تم رصد ${deletes} عمليات حذف خلال آخر ساعة.`, 'راجع سجل الأمان وتأكد من أن العمليات متوقعة.'); }
  if (!findings.length) add('healthy', 'ok', 'لا توجد إجراءات مطلوبة', 'المؤشرات التي تم فحصها تبدو سليمة.', 'استمر في المتابعة الدورية.');
  return findings;
}
export function summarizeRun(findings) { return findings.reduce((s, x) => { s.total++; s[x.severity] = (s[x.severity] || 0) + 1; return s; }, { total: 0, critical: 0, warning: 0, ok: 0 }); }
export function buildOperationsReport(runs, period = 'all', now = Date.now()) { const cutoff = period === 'day' ? now - 86400000 : period === 'week' ? now - 7 * 86400000 : 0; return { schema: 'project-zest-operations-report', version: 1, generated_at: new Date(now).toISOString(), period, runs: runs.filter((r) => Number(r.at) >= cutoff) }; }
