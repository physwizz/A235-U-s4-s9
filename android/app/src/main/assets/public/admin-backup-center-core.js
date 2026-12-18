const FORMAT = 'project-zest-admin-backup';
const VERSION = 1;

export async function sha256(value) {
  const bytes = new TextEncoder().encode(typeof value === 'string' ? value : JSON.stringify(value));
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return [...new Uint8Array(digest)].map((n) => n.toString(16).padStart(2, '0')).join('');
}

export function validatePayload(payload) {
  if (!payload || !Array.isArray(payload.releases) || payload.releases.length > 500) throw new Error('invalid_payload');
  if (payload.suggestions != null && !Array.isArray(payload.suggestions)) throw new Error('invalid_payload');
  for (const r of payload.releases) {
    if (!r || typeof r.name !== 'string' || !r.name.trim() || typeof r.url !== 'string' || !/^https:\/\//i.test(r.url)) throw new Error('invalid_release');
  }
  return payload;
}

export async function createEnvelope(payload, createdAt = new Date().toISOString()) {
  validatePayload(payload);
  const canonical = JSON.stringify(payload);
  return { format: FORMAT, version: VERSION, createdAt, payload, checksum: { algorithm: 'SHA-256', value: await sha256(canonical) } };
}

export async function verifyEnvelope(envelope) {
  if (!envelope || envelope.format !== FORMAT || envelope.version !== VERSION || !envelope.checksum || envelope.checksum.algorithm !== 'SHA-256') throw new Error('unsupported_backup');
  validatePayload(envelope.payload);
  const actual = await sha256(JSON.stringify(envelope.payload));
  if (actual !== envelope.checksum.value) throw new Error('checksum_mismatch');
  return { valid: true, releases: envelope.payload.releases.length, suggestions: (envelope.payload.suggestions || []).length, createdAt: envelope.createdAt || null };
}

export function compareEnvelopes(left, right) {
  validatePayload(left?.payload);
  validatePayload(right?.payload);
  const key = (r) => String(r.id || `${r.name}\u0000${r.url}`);
  const a = new Map(left.payload.releases.map((r) => [key(r), r]));
  const b = new Map(right.payload.releases.map((r) => [key(r), r]));
  let added = 0, removed = 0, changed = 0, unchanged = 0;
  for (const [k, item] of b) {
    if (!a.has(k)) added++;
    else if (JSON.stringify(a.get(k)) !== JSON.stringify(item)) changed++;
    else unchanged++;
  }
  for (const k of a.keys()) if (!b.has(k)) removed++;
  return { added, removed, changed, unchanged, leftCount: a.size, rightCount: b.size };
}
