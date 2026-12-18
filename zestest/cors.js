// CORS + basic response headers. This is the ONLY place that sets Access-Control-Allow-Origin.
import { siteOrigins } from './origins.js';

export function withCors(res, request, env) {
    const h = new Headers(res.headers);
    const o = request.headers.get('Origin');
    if (o && siteOrigins(env, request).includes(o)) {
        h.set('Access-Control-Allow-Origin', o);
        h.set('Access-Control-Expose-Headers', 'X-Zest-Token');
    }
    else
        h.delete('Access-Control-Allow-Origin');
    h.append('Vary', 'Origin');
    h.set('X-Content-Type-Options', 'nosniff');
    return new Response(res.body, { status: res.status, statusText: res.statusText, headers: h });
}

export const jsonResponse = (d, status = 200) => new Response(JSON.stringify(d), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' } });
