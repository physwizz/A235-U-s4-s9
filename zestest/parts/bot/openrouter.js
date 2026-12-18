// Same provider and key as the site's /api/assistant (worker.js): secret OPENROUTER_API_KEY, optional OPENROUTER_MODEL.
// Returns '' when there is no key or the call fails, so the caller falls back to Workers AI.
export async function openRouter(env, messages, extra = {}) {
    if (!env.OPENROUTER_API_KEY)
        return '';
    try {
        const r = await fetch('https://openrouter.ai/api/v1/chat/completions', {
            method: 'POST',
            headers: { Authorization: 'Bearer ' + env.OPENROUTER_API_KEY, 'Content-Type': 'application/json', 'X-Title': 'Project Zest' },
            body: JSON.stringify({ model: env.OPENROUTER_MODEL || 'openrouter/auto', max_tokens: 700, ...extra, messages }),
            signal: AbortSignal.timeout(20000),
        });
        if (!r.ok) {
            console.warn('openrouter HTTP ' + r.status);
            return '';
        }
        const d = await r.json();
        return String(d?.choices?.[0]?.message?.content || '').replace(/<think>[\s\S]*?<\/think>/gi, '').trim();
    }
    catch (e) {
        console.warn('openrouter failed: ' + e?.message);
        return '';
    }
}
