// Admin mutation audit. Stores metadata only (never bodies, credentials, tokens or IPs).
// KV keeps the latest 200 successful mutations; reads are owner-only in auth-routes.js.
const KEY = 'admin:audit';
export const AUDIT_MAX = 200;
const METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
const safeCountry = (value) => /^[A-Z]{2}$/.test(String(value || '').toUpperCase()) ? String(value).toUpperCase() : '??';
const safeStatus = (value) => Number.isInteger(Number(value)) && Number(value) >= 200 && Number(value) <= 599 ? Number(value) : 500;

// Normalize dynamic identifiers while retaining useful route names.
const looksLikeId = (seg) => /\d/.test(seg) || seg.length > 48;
export const auditPath = (path) => {
    const clean = String(path || '').split(/[?#]/, 1)[0];
    const parts = clean.split('/').filter(Boolean).slice(0, 12);
    return ('/' + parts.map((seg, i) => i >= 2 && looksLikeId(seg) ? ':id' : seg.replace(/[^a-zA-Z0-9_.:-]/g, '_')).join('/')).slice(0, 100);
};

export const isAuditable = (method, path, status) =>
    Number(status) >= 200 && Number(status) < 400 && METHODS.has(String(method).toUpperCase()) && /^\/admin\//.test(String(path));

export async function auditAdmin(env, request, path, status, now = Date.now()) {
    try {
        const current = await env.ZEST.get(KEY, 'json');
        const list = Array.isArray(current) ? current.filter((x) => x && Number.isFinite(Number(x.t)) && METHODS.has(String(x.m).toUpperCase())) : [];
        list.push({
            t: Number.isFinite(Number(now)) ? Number(now) : Date.now(),
            m: String(request.method || '').toUpperCase().slice(0, 8),
            p: auditPath(path),
            s: safeStatus(status),
            cc: safeCountry(request.cf && request.cf.country),
        });
        await env.ZEST.put(KEY, JSON.stringify(list.slice(-AUDIT_MAX)));
    } catch (e) {
        // Audit storage must never turn a successful business mutation into a failed response.
        // Operational monitoring should alert on KV errors; this best-effort writer has no durable retry.
    }
}

export async function readAudit(env) {
    const current = await env.ZEST.get(KEY, 'json');
    if (!Array.isArray(current)) return [];
    return current
        .filter((x) => x && Number.isFinite(Number(x.t)) && METHODS.has(String(x.m).toUpperCase()) && typeof x.p === 'string')
        .slice(-AUDIT_MAX)
        .reverse();
}
