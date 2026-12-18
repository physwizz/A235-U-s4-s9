// Optional Cloudflare Turnstile check for the public suggestion form.
// Off by default: it only runs when the TURNSTILE_SECRET secret exists. The site side needs TURNSTILE_SITEKEY in config.js
// and the CSP additions described in README ("Turnstile"). Fails closed: no token or an unreachable verifier = refused.
const VERIFY = 'https://challenges.cloudflare.com/turnstile/v0/siteverify';

export const turnstileEnabled = (env) => !!env.TURNSTILE_SECRET;

export async function turnstileOk(env, token, ip) {
    if (!turnstileEnabled(env)) return true;
    if (typeof token !== 'string' || !token || token.length > 2048) return false;
    try {
        const body = new URLSearchParams({ secret: env.TURNSTILE_SECRET, response: token });
        if (ip && ip !== 'x') body.set('remoteip', ip);
        const r = await fetch(VERIFY, { method: 'POST', body });
        const j = await r.json();
        return !!(j && j.success);
    }
    catch (e) {
        return false;
    }
}
