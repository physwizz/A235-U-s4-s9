// Where did a download come from? Links we publish carry ?ref=<name> (telegram, site, xda...). Only names in this list are counted
// under their own name, so nobody can create endless counters with random values: anything else is "other", no ref is "direct".
export const REFS = ['telegram', 'site', 'xda', 'github', 'youtube', 'facebook', 'twitter', 'reddit', 'whatsapp', 'discord'];
export const REF_BUCKETS = [...REFS, 'other', 'direct'];
export const normRef = (v) => {
    const s = String(v || '').toLowerCase().trim();
    return !s ? 'direct' : REFS.includes(s) ? s : 'other';
};
export const refKey = (month, ref) => `dlref:${month}:${ref}`;
export const monthOf = (t = Date.now()) => new Date(t).toISOString().slice(0, 7);
