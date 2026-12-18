// Atomic counters with an expiry, used for every rate limit that used to live in KV.
//
// Why not KV: KV is eventually consistent and a read-then-write is not atomic, so two parallel requests could
// both pass a limit, and every counter cost a KV write (KV has a daily write quota). A Durable Object handles
// one key at a time, so "count + compare" is exact, and it deletes its own storage when the window ends.
//
// One object per key (idFromName). If the RL binding is missing (not migrated yet, or tests) the same
// functions fall back to the old KV behaviour, so nothing breaks before the first deploy.

export class RateLimiter {
    constructor(state) {
        this.state = state;
    }
    async fetch(request) {
        const { op, ttl, limit, value } = await request.json();
        const now = Date.now();
        // "claim": remember the highest number seen (a used 2FA step) and refuse anything not above it.
        // Stored apart from the counter so the two never overwrite each other.
        if (op === 'claim') {
            let c = await this.state.storage.get('c');
            if (c && c.exp <= now)
                c = null;
            if (c && !(+value > c.v))
                return Response.json({ ok: false });
            const exp = now + Math.max(1, +ttl || 60) * 1000;
            await this.state.storage.put('c', { v: +value, exp });
            await this.state.storage.setAlarm(exp + 1000);
            return Response.json({ ok: true });
        }
        // "get": read the permanent counter without changing it
        if (op === 'get')
            return Response.json({ count: (await this.state.storage.get('p')) || 0 });
        // "incr": a permanent counter (no expiry). `value` seeds it the first time (the number already kept in KV).
        if (op === 'incr') {
            let v = await this.state.storage.get('p');
            if (v == null)
                v = Math.max(0, parseInt(value, 10) || 0);
            v += 1;
            await this.state.storage.put('p', v);
            return Response.json({ count: v });
        }
        let rec = await this.state.storage.get('r');
        if (rec && rec.exp <= now)
            rec = null;
        if (op === 'peek')
            return Response.json({ count: rec ? rec.n : 0 });
        if (op === 'reset') {
            await this.state.storage.deleteAll();
            return Response.json({ count: 0 });
        }
        const n = (rec ? rec.n : 0) + 1;
        // sliding like the old KV counters: every hit renews the window
        const exp = now + Math.max(1, +ttl || 60) * 1000;
        await this.state.storage.put('r', { n, exp });
        await this.state.storage.setAlarm(Math.max(exp, await this.claimExp()) + 1000);
        return Response.json({ count: n, ok: limit == null || n <= limit });
    }
    async claimExp() {
        const c = await this.state.storage.get('c');
        return c ? c.exp : 0;
    }
    async alarm() {
        const now = Date.now();
        const rec = await this.state.storage.get('r');
        const c = await this.state.storage.get('c');
        const live = Math.max(rec && rec.exp > now ? rec.exp : 0, c && c.exp > now ? c.exp : 0);
        if (!live)
            await this.state.storage.delete(['r', 'c']); // never touches the permanent counter 'p'
        else
            await this.state.storage.setAlarm(live + 1000);
    }
}

async function call(env, key, body) {
    const stub = env.RL.get(env.RL.idFromName(String(key)));
    const r = await stub.fetch('https://rl/', { method: 'POST', body: JSON.stringify(body) });
    return r.json();
}

const kvTtl = (s) => Math.max(60, Math.ceil(s)); // KV refuses a TTL under 60 s

// how many hits are in the current window (does not count)
export async function rlPeek(env, key) {
    if (env.RL)
        return (await call(env, key, { op: 'peek' })).count;
    return parseInt((await env.ZEST.get(key)) || '0', 10);
}

// count one hit. ok === false once the count passes `limit` (omit limit to only count)
export async function rlHit(env, key, ttlSec, limit) {
    if (env.RL)
        return call(env, key, { op: 'hit', ttl: ttlSec, limit });
    const n = parseInt((await env.ZEST.get(key)) || '0', 10) + 1;
    await env.ZEST.put(key, String(n), { expirationTtl: kvTtl(ttlSec) });
    return { count: n, ok: limit == null || n <= limit };
}

export async function rlReset(env, key) {
    if (env.RL)
        await call(env, key, { op: 'reset' });
    else
        await env.ZEST.delete(key);
}

// Atomically mark `value` (e.g. a 2FA time step) as used. ok === false if the same or a higher value was
// already claimed, so two parallel requests with the same code cannot both succeed.
// Without the RL binding it falls back to KV (read then write, not atomic).
export async function rlClaim(env, key, value, ttlSec) {
    if (env.RL)
        return call(env, key, { op: 'claim', value, ttl: ttlSec });
    const last = parseInt((await env.ZEST.get(key)) || '-1', 10);
    if (!(value > last))
        return { ok: false };
    await env.ZEST.put(key, String(value), { expirationTtl: kvTtl(ttlSec) });
    return { ok: true };
}

// Read a permanent counter (see rlIncr). Without the RL binding the number is read from KV.
export async function rlGet(env, key) {
    if (env.RL)
        return (await call(env, key, { op: 'get' })).count;
    return parseInt((await env.ZEST.get(key)) || '0', 10);
}

// Atomic permanent counter (download counts). `seed` = the value already stored elsewhere, used only the first time.
// Without the RL binding it falls back to seed + 1 (the old read-then-write behaviour).
export async function rlIncr(env, key, seed = 0) {
    if (env.RL)
        return (await call(env, key, { op: 'incr', value: seed })).count;
    return (parseInt(seed, 10) || 0) + 1;
}
