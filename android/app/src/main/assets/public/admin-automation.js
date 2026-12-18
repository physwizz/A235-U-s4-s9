import { DEFAULT_RULES, evaluateOperations, summarizeRun, buildOperationsReport } from './admin-automation-core.js';
(() => {
  'use strict';
  const API = self.ZEST_CFG?.API, section = document.getElementById('sec-automation'); if (!API || !section) return;
  const $ = (tag, value, cls) => { const e = document.createElement(tag); if (value != null) e.textContent = value; if (cls) e.className = cls; return e; };
  const KEY = 'zest.admin.automation.v1'; let stored = {}; try { stored = JSON.parse(localStorage.getItem(KEY) || '{}'); } catch {}
  let prefs = { rules: { ...DEFAULT_RULES, ...(stored.rules || {}) }, auto: !!stored.auto, runs: Array.isArray(stored.runs) ? stored.runs.slice(0, 30) : [] };
  const card = $('section', null, 'card z-automation'), status = $('p', 'جاهز لتشغيل الفحص.', 'muted'); status.setAttribute('role', 'status'); status.setAttribute('aria-live', 'polite');
  const stats = $('div', null, 'z-auto-stats'), rulesBox = $('div', null, 'z-auto-rules'), findings = $('div', null, 'z-auto-findings'), history = $('div', null, 'z-auto-history');
  const run = $('button', '▶ تشغيل الفحص الآن', 'btn p'); run.type = 'button'; const report = $('button', '⬇ تقرير آخر 7 أيام JSON', 'btn'); report.type = 'button';
  const autoLabel = $('label', null, 'z-auto-toggle'), auto = $('input'); auto.type = 'checkbox'; auto.checked = prefs.auto; autoLabel.append(auto, $('span', 'فحص تلقائي كل 15 دقيقة أثناء فتح لوحة الإدارة فقط'));
  const controls = $('div', null, 'row2'); controls.append(run, report);
  card.append($('h2', 'التشغيل الذكي وأتمتة العمليات'), $('p', 'قواعد مراقبة قابلة للتخصيص، توصيات تشغيلية، وسجل تنفيذ محلي. لا ينفذ المركز تغييرات على الخادم تلقائيًا.', 'muted'), autoLabel, rulesBox, controls, status, stats, findings, $('h3', 'سجل الفحوصات على هذا الجهاز'), history); section.append(card);
  const ruleLabels = { health: 'سلامة الخدمة', storage: 'اتصال KV', cron: 'المهام الدورية', backup: 'النسخ الاحتياطي', audit: 'نشاط الحذف الإداري' };
  function save() { try { localStorage.setItem(KEY, JSON.stringify(prefs)); } catch {} }
  function renderRules() { rulesBox.replaceChildren(); for (const [key, label] of Object.entries(ruleLabels)) { const wrap = $('label', null, 'z-auto-rule'), input = $('input'); input.type = 'checkbox'; input.checked = prefs.rules[key] !== false; input.addEventListener('change', () => { prefs.rules[key] = input.checked; save(); }); wrap.append(input, $('span', label)); rulesBox.append(wrap); } }
  function renderHistory() { history.replaceChildren(); if (!prefs.runs.length) { history.append($('p', 'لا توجد فحوصات محفوظة حتى الآن.', 'muted')); return; } for (const item of prefs.runs.slice(0, 10)) { const s = summarizeRun(item.findings || []), row = $('article', null, 'z-auto-history-row'); row.append($('b', new Date(item.at).toLocaleString('ar-EG')), $('span', `إجمالي ${s.total} · حرجة ${s.critical} · تحذيرات ${s.warning} · سليمة ${s.ok}`)); history.append(row); } }
  function renderFindings(items) { findings.replaceChildren(); for (const x of items) { const row = $('article', null, 'z-auto-finding'); row.dataset.severity = x.severity; row.append($('b', x.title), $('p', x.detail), $('small', `الإجراء المقترح: ${x.action}`)); findings.append(row); } }
  async function request(path, token, allowUnhealthy = false) { const response = await fetch(new URL(path, API), token ? { headers: { Authorization: `Bearer ${token}` } } : undefined); const data = await response.json().catch(() => ({})); if (!response.ok && !allowUnhealthy) throw new Error(data.error || `HTTP ${response.status}`); return data; }
  async function execute() {
    if (!sessionStorage.getItem('zadm')) { status.textContent = 'سجّل دخول المالك أولاً.'; return; }
    run.disabled = true; status.textContent = 'جارٍ فحص المؤشرات...';
    try { const [health, audit] = await Promise.all([request('health', null, true), request('admin/audit', sessionStorage.getItem('zadm'))]); const items = evaluateOperations({ health, audit: Array.isArray(audit) ? audit : [], rules: prefs.rules }); const record = { at: Date.now(), findings: items }; prefs.runs = [record, ...prefs.runs].slice(0, 30); save(); renderFindings(items); renderHistory(); const s = summarizeRun(items); stats.replaceChildren(...[['إجمالي النتائج', s.total], ['حرجة', s.critical], ['تحذيرات', s.warning], ['سليمة', s.ok]].map(([k, v]) => { const el = $('div', null, 'z-auto-stat'); el.append($('small', k), $('b', String(v))); return el; })); status.textContent = `اكتمل الفحص في ${new Date(record.at).toLocaleTimeString('ar-EG')}.`; }
    catch (error) { status.textContent = `تعذر إكمال الفحص: ${error.message}`; } finally { run.disabled = false; }
  }
  run.addEventListener('click', execute); auto.addEventListener('change', () => { prefs.auto = auto.checked; save(); startTimer(); });
  report.addEventListener('click', () => { const data = buildOperationsReport(prefs.runs, 'week'); const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })); const a = $('a'); a.href = url; a.download = `project-zest-operations-${new Date().toISOString().slice(0, 10)}.json`; a.click(); URL.revokeObjectURL(url); });
  let timer = null; function startTimer() { if (timer) clearInterval(timer); timer = prefs.auto && sessionStorage.getItem('zadm') ? setInterval(execute, 900000) : null; }
  document.addEventListener('zadm:in', startTimer); document.addEventListener('zadm:loaded', startTimer); document.addEventListener('zadm:tab', (e) => { if (e.detail === 'automation' && sessionStorage.getItem('zadm')) execute(); });
  document.addEventListener('zadm:out', () => { if (timer) clearInterval(timer); timer = null; status.textContent = 'تم إيقاف الفحص بعد تسجيل الخروج.'; findings.replaceChildren(); });
  renderRules(); renderHistory(); startTimer();
})();
