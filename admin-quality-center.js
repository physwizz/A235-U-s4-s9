// Project Zest v240: read-only quality, integrations, permissions, accessibility and release checks.
(() => {
  'use strict';
  const API = self.ZEST_CFG?.API;
  const tabs = [
    ['performance', '⚡ الأداء والاعتمادية'],
    ['integrations', '🔌 التكاملات وواجهات API'],
    ['permissions', '🔐 الصلاحيات'],
    ['accessibility', '♿ سهولة الوصول'],
    ['release', '🚀 جاهزية الإصدار']
  ];
  const $ = (tag, value, cls) => { const el = document.createElement(tag); if (value != null) el.textContent = value; if (cls) el.className = cls; return el; };
  const button = (label, cls = 'btn sm') => { const el = $('button', label, cls); el.type = 'button'; return el; };
  const card = (title, description) => { const el = $('section', null, 'card z-quality-card'); el.append($('h2', title), $('p', description, 'muted')); return el; };
  const status = (parent, message, kind = 'muted') => { const el = $('p', message, kind); el.setAttribute('role', 'status'); parent.append(el); return el; };
  const addStat = (parent, label, value) => { const el = $('div', null, 'z-quality-stat'); el.append($('small', label), $('b', String(value))); parent.append(el); };
  const nav = document.getElementById('tabs');
  const content = document.querySelector('.adm-content');
  if (!nav || !content) return;

  for (const [name, label] of tabs) {
    if (!document.getElementById(`sec-${name}`)) {
      const tab = button(label); tab.dataset.tab = name; tab.setAttribute('role', 'tab'); tab.setAttribute('aria-controls', `sec-${name}`); tab.dataset.admin = '';
      nav.append(tab);
      const section = $('div'); section.className = 'adm-sec'; section.id = `sec-${name}`; section.setAttribute('role', 'tabpanel'); section.hidden = true; content.append(section);
    }
  }

  const perf = document.getElementById('sec-performance');
  const perfCard = card('مؤشرات الأداء والاعتمادية', 'قياسات محلية من المتصفح الحالي؛ لا يتم إرسال بيانات الأداء إلى خادم خارجي.');
  const perfStats = $('div', null, 'z-quality-stats');
  const perfStatus = status(perfCard, 'اضغط تحديث لقراءة القياسات المتاحة.');
  const perfRefresh = button('تحديث القياسات', 'btn sm p');
  perfCard.append(perfStats, perfRefresh); perf.append(perfCard);
  function renderPerf() {
    perfStats.replaceChildren();
    const snap = window.ZestPerf?.snapshot?.() || {};
    const m = snap.metrics || {};
    addStat(perfStats, 'وضع الأداء', snap.mode || 'غير متاح');
    addStat(perfStats, 'LCP', m.lcp == null ? '—' : `${m.lcp} ms`);
    addStat(perfStats, 'INP (تقديري)', m.inp == null ? '—' : `${m.inp} ms`);
    addStat(perfStats, 'CLS', m.cls == null ? '—' : m.cls);
    addStat(perfStats, 'المهام الطويلة', m.longTasks ?? '—');
    addStat(perfStats, 'زمن المهام الطويلة', m.totalLongTaskMs == null ? '—' : `${m.totalLongTaskMs} ms`);
    addStat(perfStats, 'أخطاء JavaScript', m.jsErrors ?? '—');
    addStat(perfStats, 'رفض الوعود غير المعالج', m.unhandledRejections ?? '—');
    addStat(perfStats, 'أخطاء تحميل الموارد', m.resourceErrors ?? '—');
    addStat(perfStats, 'الموارد البطيئة', m.slowResources ?? '—');
    addStat(perfStats, 'استهلاك الذاكرة', m.memory ? `${m.memory.usedMB}/${m.memory.limitMB} MB` : 'غير متاح');
    addStat(perfStats, 'FCP', m.paint == null ? '—' : `${m.paint} ms`);
    addStat(perfStats, 'وقت الاستجابة', m.navigation?.responseStart == null ? '—' : `${m.navigation.responseStart} ms`);
    const h = snap.health;
    perfStatus.textContent = !window.ZestPerf ? 'محرك القياس غير متاح في هذه الصفحة.' : h?.status === 'healthy' ? `الحالة مستقرة: ${h.passed} فحوص ضمن الحدود. القياسات محلية لهذا التبويب.` : h?.status === 'attention' ? `تحتاج مراجعة: ${h.failed} فحوص خارج الحدود، و${h.unknown} غير متاحة.` : 'يتم جمع القياسات؛ بعض المؤشرات لم تتوفر بعد.';
  }
  perfRefresh.addEventListener('click', renderPerf);

  const integrations = document.getElementById('sec-integrations');
  const intCard = card('صحة التكاملات وواجهات API', 'فحص اتصالي للواجهات المعروفة فقط. لا يتم عرض الأسرار أو تعديل إعدادات الربط.');
  const intStats = $('div', null, 'z-quality-stats');
  const intStatus = status(intCard, 'لم يتم إجراء فحص بعد.');
  const intInventory = $('div', null, 'z-quality-inventory');
  const intRun = button('فحص الاتصال والتكاملات', 'btn sm p');
  intCard.append(intStats, intInventory, intRun); integrations.append(intCard);
  async function probe(path) {
    const start = performance.now();
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 5000);
      let response;
      try { response = await fetch(new URL(path, API), { method: 'GET', cache: 'no-store', headers: { Accept: 'application/json' }, signal: controller.signal }); }
      finally { clearTimeout(timer); }
      const body = await response.json().catch(() => ({}));
      return { path, ok: response.ok, status: response.status, ms: Math.round(performance.now() - start), detail: path === 'version' ? `نسخة Worker: ${body.version ?? 'غير معروفة'}` : (body.ok === false ? 'الخدمة أبلغت عن مشكلة' : 'استجابة سليمة') };
    } catch (error) { return { path, ok: false, status: '—', ms: Math.round(performance.now() - start), detail: error?.name === 'AbortError' ? 'انتهت مهلة الاتصال (5 ثوانٍ)' : error?.name === 'TypeError' ? 'تعذر الاتصال' : 'فشل الفحص' }; }
  }
  const integrationLabels = { configured: 'مضبوط', fallback: 'يعمل بوضع احتياطي', optional: 'اختياري / غير مفعّل', 'not-initialized': 'لم يُهيأ بعد', misconfigured: 'إعداد غير مكتمل', missing: 'مفقود' };
  intRun.addEventListener('click', async () => {
    intRun.disabled = true; intStatus.textContent = 'جارٍ فحص نقاط الخدمة والتكاملات...'; intStats.replaceChildren(); intInventory.replaceChildren();
    if (!API) { intStatus.textContent = 'عنوان API غير مضبوط في config.js.'; intRun.disabled = false; return; }
    const token = sessionStorage.getItem('zadm') || '';
    const results = await Promise.allSettled([
      probe('health'), probe('version'),
      (async () => {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 5000);
        try { return await fetch(new URL('admin/integrations', API), { headers: { Authorization: `Bearer ${token}`, Accept: 'application/json' }, cache: 'no-store', signal: controller.signal }); }
        finally { clearTimeout(timer); }
      })()
    ]);
    const settled = results.slice(0, 2).map((item, index) => item.status === 'fulfilled' ? item.value : ({ path: ['health', 'version'][index], ok: false, status: '—', ms: 0, detail: 'فشل غير متوقع أثناء الفحص' }));
    for (const result of settled) {
      const row = $('div', null, 'z-quality-result'); row.dataset.state = result.ok ? 'ok' : 'bad';
      row.append($('b', result.path), $('span', `HTTP ${result.status} · ${result.ms} ms`), $('small', result.detail)); intStats.append(row);
    }
    const inventoryResult = results[2];
    if (inventoryResult.status === 'fulfilled' && inventoryResult.value.ok) {
      const report = await inventoryResult.value.json().catch(() => null);
      if (report?.integrations) {
        const title = $('h3', 'حالة إعدادات التكاملات'); title.className = 'z-quality-subtitle'; intInventory.append(title);
        for (const item of report.integrations) {
          const row = $('div', null, 'z-quality-result');
          row.dataset.state = item.state === 'configured' ? 'ok' : ['missing', 'misconfigured'].includes(item.state) ? 'bad' : 'warn';
          row.append($('b', item.label), $('span', integrationLabels[item.state] || item.state), $('small', item.detail)); intInventory.append(row);
        }
        const scale = report.scaling || {};
        const scaleCard = $('div', null, 'z-quality-scale');
        scaleCard.append($('b', 'حدود وقواعد التوسع'), $('p', `بنية ${scale.workerArchitecture || '—'} · جلسات الإدارة القصوى ${scale.maxAdminSessions ?? '—'} · حد الطلب ${scale.maxRequestBodyBytes ?? '—'} بايت · مسارات Cache ${scale.publicCachedRoutes ?? '—'} · ETag ${scale.etagSupport ? 'مفعّل' : 'غير متاح'} · Pagination ${scale.boundedAdminPagination ? 'مفعّل' : 'غير متاح'}`));
        intInventory.append(scaleCard);
        intStatus.textContent = 'اكتمل فحص Worker وجرد إعدادات التكاملات. حالة مضبوط تعني وجود الإعداد فقط، ولا تثبت توافر المزود الخارجي لحظيًا.';
      } else intStatus.textContent = 'استجاب Worker لكن تقرير التكاملات غير مكتمل.';
    } else {
      const response = inventoryResult.status === 'fulfilled' ? inventoryResult.value : null;
      intStatus.textContent = response?.status === 403 ? 'جرد التكاملات متاح لحساب المالك فقط.' : response?.status === 401 ? 'انتهت جلسة الإدارة؛ سجّل الدخول مجددًا.' : 'تعذر جلب جرد التكاملات؛ تحقق من الجلسة وإعدادات API.';
    }
    intRun.disabled = false;
  });

  const permissions = document.getElementById('sec-permissions');
  const permCard = card('مصفوفة الصلاحيات الحالية', 'عرض توضيحي للقيود المطبقة في واجهة الإدارة. لا يغيّر أدوار الفريق أو صلاحيات الخادم.');
  const permStats = $('div', null, 'z-quality-stats');
  const isEditor = document.body.classList.contains('editor');
  const adminTabs = [...nav.querySelectorAll('[data-admin]')];
  addStat(permStats, 'الدور في الواجهة', isEditor ? 'محرر' : 'مالك / مشرف');
  addStat(permStats, 'أقسام الإدارة المقيدة', adminTabs.length);
  addStat(permStats, 'الأقسام المتاحة للمستخدم الحالي', adminTabs.filter(x => !x.hidden && getComputedStyle(x).display !== 'none').length);
  permCard.append(permStats);
  const permList = $('ul');
  for (const item of [
    'الأقسام الموسومة data-admin تخضع لقيد واجهة الإدارة.',
    'سجل التدقيق يتحقق من صلاحية المالك على الخادم.',
    'عمليات الإدارة الحساسة تعتمد على جلسة API وليس إظهار الزر فقط.',
    'هذه الصفحة لا تمنح صلاحيات جديدة ولا تعتبر بديلًا عن اختبار تفويض الخادم.'
  ]) permList.append($('li', item));
  permCard.append(permList); permissions.append(permCard);

  const accessibility = document.getElementById('sec-accessibility');
  const a11yCard = card('فحص سهولة الوصول', 'فحص ساكن لعناصر الصفحة الحالية. لا يغني عن اختبار قارئ الشاشة أو مراجعة التباين يدويًا.');
  const a11yStats = $('div', null, 'z-quality-stats');
  const a11yStatus = status(a11yCard, 'اضغط بدء الفحص لتحليل الصفحة.');
  const a11yRun = button('بدء فحص الصفحة', 'btn sm p');
  const a11yList = $('ul', null, 'z-quality-findings');
  a11yCard.append(a11yStats, a11yRun, a11yList); accessibility.append(a11yCard);
  a11yRun.addEventListener('click', () => {
    const root = document.querySelector('#panel') || document.body;
    const findings = [];
    const controls = [...root.querySelectorAll('button,input,select,textarea')].filter(el => !el.disabled && el.type !== 'hidden');
    const unlabeled = controls.filter(el => !(el.labels?.length) && !el.getAttribute('aria-label') && !el.getAttribute('aria-labelledby') && !(el.textContent || '').trim());
    const images = [...root.querySelectorAll('img:not([alt])')];
    const duplicateIds = [...root.querySelectorAll('[id]')].map(el => el.id).filter((id, i, all) => all.indexOf(id) !== i);
    const emptyLinks = [...root.querySelectorAll('a')].filter(el => !el.getAttribute('aria-label') && !(el.textContent || '').trim() && !el.querySelector('img[alt]'));
    if (unlabeled.length) findings.push(`${unlabeled.length} عنصر تحكم بلا تسمية واضحة`);
    if (images.length) findings.push(`${images.length} صورة بلا خاصية alt`);
    if (duplicateIds.length) findings.push(`${new Set(duplicateIds).size} معرف HTML مكرر`);
    if (emptyLinks.length) findings.push(`${emptyLinks.length} رابط بلا اسم مفهوم`);
    if (!findings.length) findings.push('لم تظهر مخالفات من الفئات التي يفحصها هذا الاختبار.');
    a11yStats.replaceChildren(); addStat(a11yStats, 'عناصر التحكم', controls.length); addStat(a11yStats, 'تسميات ناقصة', unlabeled.length); addStat(a11yStats, 'صور بلا alt', images.length); addStat(a11yStats, 'معرفات مكررة', new Set(duplicateIds).size);
    a11yList.replaceChildren(...findings.map(x => $('li', x)));
    a11yStatus.textContent = `انتهى الفحص: ${findings.length === 1 && findings[0].startsWith('لم تظهر') ? 'لا توجد نتائج ضمن الفحوص المحددة' : 'توجد نقاط تحتاج مراجعة'}.`;
  });

  const release = document.getElementById('sec-release');
  const relCard = card('قائمة جاهزية الإصدار', 'فحوص ما قبل الإطلاق للقراءة فقط. لا يتم النشر أو تغيير إعدادات الإنتاج من هنا.');
  const relStats = $('div', null, 'z-quality-stats');
  const relStatus = status(relCard, 'لم يتم تشغيل فحوص الجاهزية بعد.');
  const relRun = button('تشغيل فحوص الجاهزية', 'btn sm p');
  const relList = $('ul', null, 'z-quality-findings'); relCard.append(relStats, relRun, relList); release.append(relCard);
  relRun.addEventListener('click', async () => {
    relRun.disabled = true; relList.replaceChildren(); relStatus.textContent = 'جارٍ تنفيذ الفحوص...';
    const checks = [
      ['جلسة الإدارة', !!sessionStorage.getItem('zadm'), 'يلزم تسجيل الدخول قبل العمليات الإدارية.'],
      ['إعداد API', !!API, 'تحقق من config.js.'],
      ['اتصال HTTPS', location.protocol === 'https:' || location.hostname === 'localhost', 'الإنتاج يجب أن يعمل عبر HTTPS.'],
      ['محرك الأداء', !!window.ZestPerf, 'تأكد من تحميل perf-engine.js.'],
      ['وضع تقليل الحركة', matchMedia('(prefers-reduced-motion: reduce)').matches || document.documentElement.dataset.perfMode !== 'off', 'احترم تفضيل تقليل الحركة.']
    ];
    if (API) {
      const [health, version] = await Promise.all([probe('health'), probe('version')]);
      checks.push(['Worker Health', health.ok && health.status === 200, health.detail], ['Worker Version', version.ok && version.status === 200, version.detail]);
    }
    const passed = checks.filter(x => x[1]).length;
    relStats.replaceChildren(); addStat(relStats, 'اجتاز', passed); addStat(relStats, 'يحتاج مراجعة', checks.length - passed);
    for (const [name, ok, detail] of checks) { const li = $('li', `${ok ? '✓' : '!' } ${name} — ${detail}`); li.dataset.state = ok ? 'ok' : 'warn'; relList.append(li); }
    relStatus.textContent = `${passed} من ${checks.length} فحوص اجتازت. يلزم إكمال الاختبارات الآلية ومراجعة النشر خارج هذه اللوحة.`;
    relRun.disabled = false;
  });

  document.addEventListener('zadm:out', () => {
    for (const el of [intStats, intInventory, relStats]) el.replaceChildren();
    intStatus.textContent = 'سجّل الدخول لإجراء فحوص الخدمة.';
  });
})();
