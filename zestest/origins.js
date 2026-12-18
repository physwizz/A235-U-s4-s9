// ONE place that decides which website origins may talk to the Worker (CORS + chat socket).
// Changing domain? Set the SITE_URL variable on the Worker (or run tools/set-domain.py, which also edits DEFAULT_SITE).
// - SITE_URL set      -> only that origin
// - SITE_URL missing  -> DEFAULT_SITE
// - EXTRA_ORIGINS     -> optional comma-separated list (e.g. keep the old workers.dev address during a move)
// - localhost         -> only for requests that themselves go to localhost (wrangler dev), never in production
export const DEFAULT_SITE = 'https://projectzest.velytz.workers.dev';

const originOf = (v) => { try { return new URL(String(v).trim()).origin; } catch (_) { return null; } };

export function siteOrigins(env, request) {
    const list = [originOf(env && env.SITE_URL) || DEFAULT_SITE];
    if (env && env.EXTRA_ORIGINS)
        for (const p of String(env.EXTRA_ORIGINS).split(',')) { const o = originOf(p); if (o) list.push(o); }
    try {
        const h = new URL(request.url).hostname;
        if (h === 'localhost' || h === '127.0.0.1') list.push('http://localhost:8787');
    } catch (_) { }
    return list;
}
