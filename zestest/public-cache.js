// Short cache for the public GET endpoints (/roms, /latest, /site): fewer KV reads.
//  1. in-memory, per Worker instance (always on)
//  2. Cache API, shared by every instance of the data centre. It does nothing on *.workers.dev, so it is only
//     used on a custom domain. An admin change deletes the entries (in the data centre that served it).
// The Cache-Control header also lets a CDN in front keep the answer for 30 s.
export const PUBLIC_PATHS = ['/roms', '/latest', '/site', '/projects'];
export const PUBLIC_CACHE_CONTROL = 'public, max-age=0, s-maxage=30, stale-while-revalidate=60, stale-if-error=86400';
const TTL = 30000;
const mem = new Map();

const edge = (url) => {
    try {
        if (typeof caches === 'undefined' || !caches.default || /\.workers\.dev$/.test(url.hostname)) return null;
        return caches.default;
    }
    catch (e) { return null; }
};
const edgeKey = (url, path) => new Request(url.origin + '/__pub' + path);

export async function cacheGet(url, path) {
    const hit = mem.get(path);
    if (hit && hit.t > Date.now()) return new Response(hit.body, { status: hit.status, headers: hit.headers });
    const c = edge(url);
    if (c) {
        const r = await c.match(edgeKey(url, path)).catch(() => null);
        if (r) return r;
    }
    return null;
}

export async function cachePut(url, path, res, ctx) {
    const h = new Headers(res.headers);
    h.set('Cache-Control', PUBLIC_CACHE_CONTROL);
    const body = await res.text();
    mem.set(path, { t: Date.now() + TTL, body, status: 200, headers: [...h] });
    const c = edge(url);
    if (c) {
        const p = c.put(edgeKey(url, path), new Response(body, { status: 200, headers: h })).catch(() => { });
        if (ctx && ctx.waitUntil) ctx.waitUntil(p);
    }
    return new Response(body, { status: 200, headers: h });
}

export function cacheClear(url, ctx) {
    mem.clear();
    const c = edge(url);
    if (c) {
        const p = Promise.all(PUBLIC_PATHS.map((x) => c.delete(edgeKey(url, x)))).catch(() => { });
        if (ctx && ctx.waitUntil) ctx.waitUntil(p);
    }
}

// ETag on the public GETs: the same answer costs a 304 with no body when the client (or a CDN, or an RSS reader) asks again.
// The tag is a hash of the body, so it changes exactly when the data does (an admin change, a new download count).
export async function withEtag(request, res) {
    if (res.status !== 200) return res;
    const body = await res.arrayBuffer();
    const d = new Uint8Array(await crypto.subtle.digest('SHA-256', body));
    let hex = '';
    for (const b of d.slice(0, 12)) hex += b.toString(16).padStart(2, '0');
    const tag = '"' + hex + '"';
    const h = new Headers(res.headers);
    h.set('ETag', tag);
    const inm = request.headers.get('If-None-Match') || '';
    if (inm && inm.split(',').some((x) => x.trim().replace(/^W\//, '') === tag || x.trim() === '*'))
        return new Response(null, { status: 304, headers: h });
    return new Response(body, { status: 200, headers: h });
}
