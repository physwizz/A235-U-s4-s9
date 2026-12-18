// Low-level statistics/configuration primitives. No dependency on feature modules.
export const sleep = ms => new Promise(r => setTimeout(r, ms));
export const DAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
export const WK_DEF = { on: true, day: 5, last: '', pub: true };
export const AU_DEF = { on: false, ch: true, grp: true, base: false, seen: [] };
export const ML_DEF = { on: false, chat: '', title: '', cats: { ban: true, mute: true, admin: true, del: true, warn: true } };
// a JSON setting with a 60 s in-memory cache (the hook runs on every group message)
export const MEMC = new Map();
export async function cfgGet(env, key, def) {
    const c = MEMC.get(key);
    if (c && Date.now() - c.t < 60000)
        return c.v;
    const v = { ...def, ...(await env.ZEST.get(key, 'json') || {}) };
    MEMC.set(key, { t: Date.now(), v });
    return v;
}
export async function cfgSet(env, key, v) { MEMC.set(key, { t: Date.now(), v }); await env.ZEST.put(key, JSON.stringify(v)); }
// Cairo date / hour / weekday
export function cairo(ts = Date.now()) {
    const p = Object.fromEntries(new Intl.DateTimeFormat('en-GB', { timeZone: 'Africa/Cairo', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', hour12: false, weekday: 'short' }).formatToParts(new Date(ts)).map(x => [x.type, x.value]));
    return { date: `${p.year}-${p.month}-${p.day}`, hour: (+p.hour) % 24, wd: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].indexOf(p.weekday) };
}
export const dayStr = i => { const d = new Date(cairo().date + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() - i); return d.toISOString().slice(0, 10); };
export let ORIGIN = '';
export async function rememberOrigin(env, o) { if (!o || o === ORIGIN)
    return; ORIGIN = o; if (await env.ZEST.get('bot:origin') !== o)
    await env.ZEST.put('bot:origin', o); }
export const siteOrigin = async (env) => ORIGIN || await env.ZEST.get('bot:origin') || (env.SITE_URL ? new URL(env.SITE_URL).origin : '');
export const coverImg = async (env) => env.SITE_URL ? new URL('post-cover.jpg', env.SITE_URL).href : await env.ZEST.get('site:image') || '';
const SB = new Map();
let sbTimer = false;
/** true only for the caller that should schedule the next flush (one timer at a time) */
export function armStatTimer() { if (sbTimer) return false; sbTimer = true; return true; }
/** takes everything buffered so far and resets the timer */
export function takeStatBuf() { sbTimer = false; const items = [...SB.entries()]; SB.clear(); return items; }
export function statBuf(key) { let r = SB.get(key); if (!r) {
    r = { m: 0, j: 0, l: 0, h: Array(24).fill(0), u: {} };
    SB.set(key, r);
} return r; }
export async function dayRecs(env, chat, from, n) {
    const ks = [];
    for (let i = from; i < from + n; i++)
        ks.push(`st:${chat}:${dayStr(i)}`);
    return (await Promise.all(ks.map(k => env.ZEST.get(k, 'json')))).filter(Boolean);
}
export function sumRecs(recs) {
    const o = { m: 0, j: 0, l: 0, h: Array(24).fill(0), u: {} };
    for (const r of recs) {
        o.m += r.m || 0;
        o.j += r.j || 0;
        o.l += r.l || 0;
        (r.h || []).forEach((n, i) => o.h[i] += n);
        for (const [id, v] of Object.entries(r.u || {})) {
            const e = o.u[id];
            if (e)
                e[0] += v[0];
            else
                o.u[id] = [v[0], v[1]];
        }
    }
    return o;
}
export const medals = ['🥇', '🥈', '🥉'];
export const BOARD_CD = new Map();
