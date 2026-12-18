import { createEnvelope, verifyEnvelope, compareEnvelopes } from './admin-backup-center-core.js';

(() => {
  'use strict';
  const API = self.ZEST_CFG?.API;
  const DB = 'project-zest-admin-backups';
  const STORE = 'snapshots';
  const MAX_BYTES = 5 * 1024 * 1024;
  const $ = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };
  const button = (label, fn) => { const b = $('button', label, 'btn sm'); b.type = 'button'; b.addEventListener('click', () => Promise.resolve(fn()).catch((e) => report(`تعذر تنفيذ العملية: ${e.message || e}`))); return b; };
  const report = (message) => { status.textContent = message; };
  const section = document.getElementById('sec-tools');
  if (!section || !API) return;

  const card = $('section', null, 'card z-backup-center');
  card.append($('h2', 'مركز النسخ الاحتياطي المتقدم'), $('p', 'خزنة محلية داخل هذا المتصفح فقط؛ لا تمثل سجل النسخ السحابي على R2. استخدم التصدير للاحتفاظ بنسخة خارج الجهاز. ', 'muted'));
  const actions = $('div', null, 'row2');
  const status = $('p', 'لم يتم فحص الخزنة بعد.', 'muted');
  const retentionLabel = $('label', 'الاحتفاظ بالنسخ المحلية');
  const retention = $('select', null, 'field');
  for (const n of [7, 14, 30]) { const o = $('option', `${n} نسخة`); o.value = String(n); retention.append(o); }
  retention.value = localStorage.getItem('zadm-backup-retention') || '14';
  retention.addEventListener('change', async () => { localStorage.setItem('zadm-backup-retention', retention.value); await prune(); await refresh(); });
  retentionLabel.append(retention);
  const list = $('div');
  const compareBar = $('div', null, 'row2');
  const left = $('select', null, 'field'), right = $('select', null, 'field');
  left.setAttribute('aria-label', 'النسخة الأولى للمقارنة'); right.setAttribute('aria-label', 'النسخة الثانية للمقارنة');
  const comparison = $('pre', null, 'z-backup-result');
  comparison.hidden = true;
  actions.append(
    button('إنشاء نسخة محلية + تنزيل', createSnapshot),
    button('فحص جميع النسخ', verifyAll),
    button('تحديث القائمة', refresh)
  );
  compareBar.append(left, right, button('قارن النسختين', compare));
  card.append(actions, retentionLabel, status, $('h3', 'سجل النسخ على هذا المتصفح'), list, $('h3', 'مقارنة نسختين'), compareBar, comparison);
  section.append(card);

  function openDb() {
    return new Promise((resolve, reject) => {
      const req = indexedDB.open(DB, 1);
      req.onupgradeneeded = () => { if (!req.result.objectStoreNames.contains(STORE)) req.result.createObjectStore(STORE, { keyPath: 'id' }); };
      req.onsuccess = () => resolve(req.result); req.onerror = () => reject(req.error || new Error('indexeddb_unavailable'));
    });
  }
  async function transaction(mode, fn) {
    const db = await openDb();
    try { return await new Promise((resolve, reject) => { const tx = db.transaction(STORE, mode); const store = tx.objectStore(STORE); let value; try { value = fn(store); } catch (e) { reject(e); return; } tx.oncomplete = () => resolve(value?.result ?? value); tx.onerror = () => reject(tx.error); tx.onabort = () => reject(tx.error || new Error('transaction_aborted')); }); }
    finally { db.close(); }
  }
  async function all() { return transaction('readonly', (s) => s.getAll()); }
  async function put(record) { return transaction('readwrite', (s) => s.put(record)); }
  async function remove(id) { return transaction('readwrite', (s) => s.delete(id)); }
  async function get(path) {
    const token = sessionStorage.getItem('zadm'); if (!token) throw new Error('سجّل دخول الأدمن أولاً');
    const res = await fetch(new URL(path, API), { headers: { Authorization: `Bearer ${token}` } });
    if (!res.ok) throw new Error(`API ${res.status}`);
    return res.json();
  }
  function download(name, text) {
    const url = URL.createObjectURL(new Blob([text], { type: 'application/json' }));
    const a = $('a'); a.href = url; a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
  async function createSnapshot() {
    const [releases, suggestions] = await Promise.all([get('admin/releases'), get('admin/suggestions')]);
    if (!Array.isArray(releases.releases) || !Array.isArray(suggestions)) throw new Error('استجابة API غير صالحة');
    const envelope = await createEnvelope({ releases: releases.releases, suggestions });
    const json = JSON.stringify(envelope, null, 2);
    if (new Blob([json]).size > MAX_BYTES) throw new Error('حجم النسخة يتجاوز 5 MiB');
    const record = { id: `${Date.now()}-${crypto.randomUUID()}`, createdAt: envelope.createdAt, bytes: new Blob([json]).size, envelope };
    await put(record); await prune(); download(`zest-admin-backup-${envelope.createdAt.slice(0, 10)}.json`, json);
    report(`تم إنشاء نسخة والتحقق من بصمتها. ${envelope.payload.releases.length} إصدار و${envelope.payload.suggestions.length} اقتراح (التصدير فقط).`);
    await refresh();
  }
  async function prune() {
    const records = (await all()).sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    for (const r of records.slice(Number(retention.value))) await remove(r.id);
  }
  async function verifyAll() {
    const records = await all(); let valid = 0, invalid = 0;
    for (const r of records) { try { await verifyEnvelope(r.envelope); valid++; } catch { invalid++; } }
    report(`نتيجة الفحص: ${valid} سليمة، ${invalid} غير سليمة من أصل ${records.length}.`);
  }
  async function compare() {
    const records = await all(); const a = records.find((r) => r.id === left.value), b = records.find((r) => r.id === right.value);
    if (!a || !b || a.id === b.id) throw new Error('اختر نسختين مختلفتين');
    await verifyEnvelope(a.envelope); await verifyEnvelope(b.envelope);
    const d = compareEnvelopes(a.envelope, b.envelope);
    comparison.textContent = `من: ${a.createdAt}\nإلى: ${b.createdAt}\nإضافات: ${d.added}\nحذف: ${d.removed}\nتعديلات: ${d.changed}\nبلا تغيير: ${d.unchanged}\nالإجمالي: ${d.leftCount} ← ${d.rightCount}`;
    comparison.hidden = false;
  }
  async function refresh() {
    let records;
    try { records = (await all()).sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt))); }
    catch (e) { report('التخزين المحلي غير متاح في هذا المتصفح.'); throw e; }
    list.replaceChildren();
    const options = records.map((r) => { const o = $('option', new Date(r.createdAt).toLocaleString('ar-EG')); o.value = r.id; return o; });
    left.replaceChildren(...options.map((o) => o.cloneNode(true))); right.replaceChildren(...options.map((o) => o.cloneNode(true)));
    if (options.length > 1) right.selectedIndex = 1;
    if (!records.length) list.append($('p', 'لا توجد نسخ محلية محفوظة بعد.', 'muted'));
    for (const r of records) {
      const item = $('div', null, 'z-backup-item');
      const info = $('div'); info.append($('b', new Date(r.createdAt).toLocaleString('ar-EG')), $('small', `${(r.bytes / 1024).toFixed(1)} KB`));
      item.append(info, button('فحص', async () => { const v = await verifyEnvelope(r.envelope); report(`النسخة سليمة: ${v.releases} إصدار، ${v.suggestions} اقتراح.`); }), button('تنزيل', () => download(`zest-admin-backup-${r.createdAt.slice(0, 10)}.json`, JSON.stringify(r.envelope, null, 2))), button('حذف', async () => { if (confirm('حذف النسخة المحلية من هذا المتصفح؟')) { await remove(r.id); await refresh(); } }));
      list.append(item);
    }
    if (records.length) report(`${records.length} نسخة محفوظة محليًا. سياسة الاحتفاظ: آخر ${retention.value} نسخة.`);
  }
  document.addEventListener('zadm:in', () => refresh().catch(() => {}));
  document.addEventListener('zadm:loaded', () => { if (sessionStorage.getItem('zadm')) refresh().catch(() => {}); });
  refresh().catch(() => {});
})();
