export function filterAudit(entries, filters = {}) {
  const q = String(filters.query || '').trim().toLocaleLowerCase();
  const method = String(filters.method || 'all').toUpperCase();
  const country = String(filters.country || 'all').toUpperCase();
  const from = filters.from ? new Date(`${filters.from}T00:00:00`).getTime() : -Infinity;
  const to = filters.to ? new Date(`${filters.to}T23:59:59.999`).getTime() : Infinity;
  return (Array.isArray(entries) ? entries : []).filter((e) => {
    const t = Number(e.t) || 0;
    if (method !== 'ALL' && String(e.m || '').toUpperCase() !== method) return false;
    if (country !== 'ALL' && String(e.cc || '').toUpperCase() !== country) return false;
    if (t < from || t > to) return false;
    if (q && ![e.m, e.p, e.s, e.cc].some((v) => String(v ?? '').toLocaleLowerCase().includes(q))) return false;
    return true;
  });
}

export function summarizeAudit(entries) {
  const rows = Array.isArray(entries) ? entries : [];
  return {
    total: rows.length,
    creates: rows.filter((e) => e.m === 'POST').length,
    updates: rows.filter((e) => ['PUT', 'PATCH'].includes(e.m)).length,
    deletes: rows.filter((e) => e.m === 'DELETE').length,
    countries: new Set(rows.map((e) => e.cc).filter(Boolean)).size,
  };
}

export function auditCsv(entries) {
  const quote = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`;
  return ['timestamp,method,path,status,country', ...(entries || []).map((e) => [new Date(Number(e.t) || 0).toISOString(), e.m, e.p, e.s, e.cc].map(quote).join(','))].join('\n');
}
