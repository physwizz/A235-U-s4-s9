import { filterAudit, summarizeAudit, auditCsv } from './admin-security-audit-core.js';

(() => {
  'use strict';
  const API = self.ZEST_CFG?.API;
  const section = document.getElementById('sec-security');
  if (!API || !section) return;
  const $ = (tag, value, cls) => { const e = document.createElement(tag); if (value != null) e.textContent = value; if (cls) e.className = cls; return e; };
  const card = $('section', null, 'card z-audit-center');
  const status = $('p', 'سجل النشاط لم يتم تحميله بعد.', 'muted');
  const stats = $('div', null, 'z-audit-stats');
  const filters = $('div', null, 'z-audit-filters');
  const query = $('input', null, 'field'); query.type = 'search'; query.placeholder = 'ابحث في المسار أو الدولة أو العملية'; query.setAttribute('aria-label', query.placeholder);
  const method = $('select', null, 'field');
  for (const [v, label] of [['all', 'كل العمليات'], ['POST', 'إنشاء / تنفيذ'], ['PUT', 'تحديث'], ['PATCH', 'تعديل جزئي'], ['DELETE', 'حذف']]) { const o = $('option', label); o.value = v; method.append(o); }
  const country = $('select', null, 'field'); country.setAttribute('aria-label', 'تصفية حسب الدولة');
  const from = $('input', null, 'field'); from.type = 'date'; from.setAttribute('aria-label', 'من تاريخ');
  const to = $('input', null, 'field'); to.type = 'date'; to.setAttribute('aria-label', 'إلى تاريخ');
  const refresh = $('button', 'تحديث السجل', 'btn sm p'); refresh.type = 'button';
  const exportBtn = $('button', 'تصدير CSV', 'btn sm'); exportBtn.type = 'button';
  const list = $('div', null, 'z-audit-list');
  filters.append(query, method, country, from, to, refresh, exportBtn);
  card.append($('h2', 'مركز الأمان وسجل نشاط الإدارة'), $('p', 'يعرض آخر 200 تغيير ناجح على واجهات الإدارة. القراءة متاحة للمالك فقط، ولا يسجل كلمات المرور أو الرموز أو محتوى الطلبات أو عناوين IP.', 'muted'), stats, filters, status, list);
  section.append(card);

  let entries = [];
  const token = () => sessionStorage.getItem('zadm');
  async function load() {
    if (!token()) throw new Error('سجّل دخول المالك أولاً.');
    const response = await fetch(new URL('admin/audit', API), { headers: { Authorization: `Bearer ${token()}` } });
    const data = await response.json().catch(() => []);
    if (response.status === 401 || response.status === 403) throw new Error('سجل النشاط متاح لحساب المالك فقط.');
    if (!response.ok || !Array.isArray(data)) throw new Error(`تعذر تحميل السجل (HTTP ${response.status}).`);
    entries = data;
    const countries = [...new Set(entries.map((e) => String(e.cc || '??').toUpperCase()))].sort();
    const previous = country.value;
    country.replaceChildren();
    const allOption = $('option', 'كل الدول'); allOption.value = 'all'; country.append(allOption);
    for (const cc of countries) { const o = $('option', cc); o.value = cc; country.append(o); }
    if (countries.includes(previous)) country.value = previous;
    render();
  }
  function render() {
    const rows = filterAudit(entries, { query: query.value, method: method.value, country: country.value, from: from.value, to: to.value });
    const s = summarizeAudit(rows);
    stats.replaceChildren(...[['الإجمالي', s.total], ['عمليات إنشاء', s.creates], ['تحديثات', s.updates], ['حذف', s.deletes], ['دول', s.countries]].map(([k, v]) => { const box = $('div', null, 'z-audit-stat'); box.append($('small', k), $('b', String(v))); return box; }));
    status.textContent = `عرض ${rows.length} من ${entries.length} سجل. السجل يحتفظ بآخر 200 تغيير ناجح.`;
    list.replaceChildren();
    if (!rows.length) { list.append($('p', 'لا توجد نتائج مطابقة للفلاتر.', 'muted')); return; }
    for (const e of rows) {
      const item = $('article', null, 'z-audit-row');
      const head = $('div', null, 'z-audit-row-head');
      head.append($('b', e.m || '—'), $('time', e.t ? new Date(e.t).toLocaleString('ar-EG') : 'وقت غير معروف'));
      item.append(head, $('code', e.p || 'مسار غير معروف'), $('span', `HTTP ${e.s ?? '—'} · ${e.cc || '??'}`, 'muted'));
      list.append(item);
    }
  }
  for (const control of [query, method, country, from, to]) control.addEventListener('input', render);
  refresh.addEventListener('click', () => load().catch((e) => { status.textContent = e.message; list.replaceChildren(); }));
  exportBtn.addEventListener('click', () => {
    const rows = filterAudit(entries, { query: query.value, method: method.value, country: country.value, from: from.value, to: to.value });
    const url = URL.createObjectURL(new Blob(['\uFEFF', auditCsv(rows)], { type: 'text/csv;charset=utf-8' }));
    const a = $('a'); a.href = url; a.download = `project-zest-admin-audit-${new Date().toISOString().slice(0, 10)}.csv`; a.click(); URL.revokeObjectURL(url);
  });
  document.addEventListener('zadm:in', () => load().catch((e) => { status.textContent = e.message; }));
  document.addEventListener('zadm:loaded', () => { if (token()) load().catch((e) => { status.textContent = e.message; }); });
  document.getElementById('out')?.addEventListener('click', () => { entries = []; list.replaceChildren(); stats.replaceChildren(); status.textContent = 'تم إخفاء السجل بعد تسجيل الخروج.'; });
  if (token()) load().catch((e) => { status.textContent = e.message; });
})();
