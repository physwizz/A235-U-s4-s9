// Request guards that run before any route: a body-size cap (413) and a Content-Type check (415).
// Every client of this API (site, admin panel, Telegram webhook) already sends JSON, so anything else with a body is refused.
import { jsonResponse as json } from './cors.js';
import { LIMITS } from './limits.js';

export const MAX_BODY = LIMITS.MAX_BODY; // the biggest legitimate body is a release with a 4000-character changelog

const isJson = (ct) => /^application\/(?:[a-z0-9.+-]+\+)?json\s*(?:;|$)/i.test(ct || '');

// -> a Response to return straight away, or the request to carry on with (re-built when its body had to be read)
export async function guardRequest(request, max = MAX_BODY) {
    const m = request.method;
    if (m === 'GET' || m === 'HEAD' || m === 'OPTIONS') return request;
    const len = request.headers.get('Content-Length');
    if (len !== null && /^\d+$/.test(len)) {
        const n = +len;
        if (n > max) return json({ error: 'payload too large' }, 413);
        if (n === 0) return request;
    }
    else if (!request.body) return request;
    if (!isJson(request.headers.get('Content-Type'))) return json({ error: 'content-type must be application/json' }, 415);
    if (len === null) { // chunked upload: there is no declared size, so read it with a cap
        const text = await request.text();
        if (new TextEncoder().encode(text).length > max) return json({ error: 'payload too large' }, 413);
        return new Request(request, { body: text });
    }
    return request;
}

// A 429 from a rate limiter tells the client when to come back: the limiters count per minute, so 60 s is always enough.
// "too many attempts" is a login / 2FA lockout whose length (1 min ... 24 h) is not known here, so no header is guessed for it.
export async function withRetryAfter(res, secs = 60) {
    if (res.status !== 429 || res.headers.has('Retry-After')) return res;
    const j = await res.clone().json().catch(() => ({}));
    if (j && j.error === 'too many attempts') return res;
    const h = new Headers(res.headers);
    h.set('Retry-After', String(secs));
    return new Response(res.body, { status: res.status, statusText: res.statusText, headers: h });
}

// Sensitive admin actions (delete a release, log out everywhere) need the credential typed again in the X-Reauth header,
// even with a valid session: a stolen or left-open session cannot do them on its own.
export function reauthOk(request, cred) {
    const h = request.headers.get('X-Reauth') || '';
    const a = new TextEncoder().encode(h), b = new TextEncoder().encode(String(cred || ''));
    let d = a.length ^ b.length;
    for (let i = 0; i < Math.max(a.length, b.length); i++) d |= (a[i] || 0) ^ (b[i] || 0);
    return !!cred && d === 0;
}

// plain text only: control characters and anything that looks like an HTML tag are removed before storing
export function cleanText(s) {
    return String(s == null ? '' : s)
        .replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/g, '')
        .replace(/<\/?[a-zA-Z!][^>]*>?/g, '')
        .trim();
}
