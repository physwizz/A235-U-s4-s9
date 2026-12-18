// Device models named in a release ("SM-A235F", "A235F"), shared by the push filter, /latest and /ota.
// A release that names no model is for everybody. "V130" style version numbers are not models, so a leading V never counts
// (this is the same rule as the device filter in roms.js).
const RE = /\b(?:SM-)?((?!V)[A-Z]\d{3}[A-Z]?)\b/g;

export const releaseModels = (r) => [...new Set([...`${(r && r.name) || ''} ${(r && r.info) || ''}`.toUpperCase().matchAll(RE)].map((m) => m[1]))];

// "sm-a235f" -> "A235F"; anything that is not a model -> ''
export const normDevice = (v) => {
    const s = String(v || '').toUpperCase().trim().replace(/^SM-/, '');
    return /^(?!V)[A-Z]\d{3}[A-Z]?$/.test(s) ? s : '';
};

// does release r suit a phone of model `dev`? (no device chosen = everything)
export const fitsDevice = (r, dev) => {
    if (!dev) return true;
    const m = releaseModels(r);
    return m.length === 0 || m.includes(dev);
};

// "beta" when the release name says so (alpha, beta, rc, test, canary), else "stable". /ota?channel=beta lists both; the default is stable only.
export const releaseChannel = (r) => (/\b(alpha|beta|rc\d*|test(ing)?|canary)\b/i.test((r && r.name) || '') ? 'beta' : 'stable');
