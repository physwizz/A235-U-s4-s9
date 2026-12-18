// GitPush core: zip reading + git planning, no DOM and no network (tested in tests/admin-gitpush.test.mjs).
// The zip reader is dependency-free on purpose: the site CSP is script-src 'self', so no CDN libraries.

const td = new TextDecoder('utf-8');
const tdStrict = new TextDecoder('utf-8', { fatal: true });
const u16 = (b, o) => b[o] | (b[o + 1] << 8);
const u32 = (b, o) => (b[o] | (b[o + 1] << 8) | (b[o + 2] << 16) | (b[o + 3] << 24)) >>> 0;
const u64 = (b, o) => u32(b, o) + u32(b, o + 4) * 2 ** 32;

/** List the entries of a zip (Uint8Array). Each entry has read() → Promise<Uint8Array>. */
export function listZip(bytes) {
  const b = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let eocd = -1;
  for (let i = b.length - 22; i >= Math.max(0, b.length - 65557); i--) {
    if (u32(b, i) === 0x06054b50) { eocd = i; break; }
  }
  if (eocd < 0) throw new Error('الملف مش zip سليم.');
  let count = u16(b, eocd + 10);
  let cdOff = u32(b, eocd + 16);
  if (cdOff === 0xffffffff || count === 0xffff) {
    const loc = eocd - 20;
    if (loc < 0 || u32(b, loc) !== 0x07064b50) throw new Error('أرشيف ZIP64 تالف.');
    const z = u64(b, loc + 8);
    if (u32(b, z) !== 0x06064b50) throw new Error('أرشيف ZIP64 تالف.');
    count = u64(b, z + 32);
    cdOff = u64(b, z + 48);
  }
  const out = [];
  let p = cdOff;
  for (let n = 0; n < count; n++) {
    if (u32(b, p) !== 0x02014b50) throw new Error('فهرس الأرشيف تالف.');
    const host = b[p + 5];
    const flags = u16(b, p + 8);
    const method = u16(b, p + 10);
    let csize = u32(b, p + 20), usize = u32(b, p + 24);
    const nl = u16(b, p + 28), xl = u16(b, p + 30), cl = u16(b, p + 32);
    const attr = u32(b, p + 38);
    let local = u32(b, p + 42);
    const name = td.decode(b.subarray(p + 46, p + 46 + nl));
    // ZIP64 extra field
    let x = p + 46 + nl;
    const xEnd = x + xl;
    while (x + 4 <= xEnd) {
      const id = u16(b, x), sz = u16(b, x + 2);
      if (id === 0x0001) {
        let q = x + 4;
        if (usize === 0xffffffff) { usize = u64(b, q); q += 8; }
        if (csize === 0xffffffff) { csize = u64(b, q); q += 8; }
        if (local === 0xffffffff) { local = u64(b, q); }
      }
      x += 4 + sz;
    }
    p = xEnd + cl;
    const unixMode = host === 3 ? attr >>> 16 : 0;
    const dir = name.endsWith('/') || (unixMode & 0o170000) === 0o040000;
    out.push({
      name, dir, size: usize, unixMode,
      encrypted: !!(flags & 1), method,
      read: () => readEntry(b, local, csize, method, flags, name),
    });
  }
  return out;
}

async function readEntry(b, local, csize, method, flags, name) {
  if (flags & 1) throw new Error(`الملف ${name} مشفّر بباسورد.`);
  if (u32(b, local) !== 0x04034b50) throw new Error(`بيانات ${name} تالفة.`);
  const start = local + 30 + u16(b, local + 26) + u16(b, local + 28);
  const raw = b.subarray(start, start + csize);
  if (method === 0) return raw.slice();
  if (method !== 8) throw new Error(`الملف ${name} مضغوط بطريقة مش مدعومة (${method}).`);
  const stream = new Blob([raw]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}

const JUNK = [/^__MACOSX\//, /(^|\/)\.DS_Store$/, /(^|\/)Thumbs\.db$/i, /(^|\/)\.git\//];

/** Files to commit: drops folders/junk, optionally strips a single top-level folder, adds a prefix. */
export function selectFiles(entries, { strip = true, folder = '' } = {}) {
  let files = entries
    .filter((e) => !e.dir)
    .map((e) => ({ ...e, path: e.name.replace(/\\/g, '/').replace(/^\/+/, '') }))
    .filter((e) => e.path && !JUNK.some((r) => r.test(e.path)) && !e.path.split('/').includes('..'));
  if (!files.length) throw new Error('الأرشيف فاضي.');
  if (strip) {
    const first = files[0].path.split('/')[0];
    if (files.every((f) => f.path.includes('/') && f.path.split('/')[0] === first)) {
      files = files.map((f) => ({ ...f, path: f.path.slice(first.length + 1) }));
    }
  }
  const prefix = String(folder).trim().replace(/^\/+|\/+$/g, '');
  return files.map((f) => ({
    ...f,
    path: (prefix ? prefix + '/' : '') + f.path,
    mode: (f.unixMode & 0o170000) === 0o120000 ? '120000' : (f.unixMode & 0o111 ? '100755' : '100644'),
  }));
}

/** Git blob id of some bytes (same as `git hash-object`). */
export async function gitSha(bytes) {
  const head = new TextEncoder().encode(`blob ${bytes.length}\0`);
  const buf = new Uint8Array(head.length + bytes.length);
  buf.set(head); buf.set(bytes, head.length);
  const h = new Uint8Array(await crypto.subtle.digest('SHA-1', buf));
  return Array.from(h, (x) => x.toString(16).padStart(2, '0')).join('');
}

/** UTF-8 text that can ride inline in a tree request, or null for binary/large files. */
export function asText(bytes, max = 1 << 20) {
  if (bytes.length > max || bytes.includes(0)) return null;
  try { return tdStrict.decode(bytes); } catch { return null; }
}

/** "user/repo", "https://github.com/user/repo(.git)" or just "repo" (+ default owner). */
export function parseRepo(input, owner = '') {
  const s = String(input || '').trim().replace(/\.git$/, '').replace(/\/+$/, '');
  const m = s.match(/github\.com[/:]([^/\s]+)\/([^/\s]+)/);
  if (m) return { owner: m[1], name: m[2] };
  if (s.includes('/')) { const [o, n] = s.split('/'); return { owner: o, name: n }; }
  return { owner: String(owner).trim(), name: s };
}

/**
 * Decide how each file reaches GitHub (mirror mode: the branch becomes exactly the zip).
 * files: [{path, mode, sha, text|null}]  existing: Map(path → {sha, mode})  known: Set of blob shas in the repo
 * → { tree: tree entries (text inline / known sha), upload: files needing a blob request, unchanged, removed }
 */
export function planMirror(files, existing = new Map(), known = new Set()) {
  const tree = [], upload = [];
  let unchanged = 0;
  for (const f of files) {
    const old = existing.get(f.path);
    if (old && old.sha === f.sha && old.mode === f.mode) { unchanged++; tree.push({ path: f.path, mode: f.mode, type: 'blob', sha: f.sha }); }
    else if (known.has(f.sha)) tree.push({ path: f.path, mode: f.mode, type: 'blob', sha: f.sha });
    else if (f.text != null) tree.push({ path: f.path, mode: f.mode, type: 'blob', content: f.text });
    else upload.push(f);
  }
  const inZip = new Set(files.map((f) => f.path));
  const removed = [...existing.keys()].filter((p) => !inZip.has(p)).length;
  return { tree, upload, unchanged, removed };
}

/** Split tree entries into requests by count and inline-text size. */
export function chunkTree(entries, maxEntries = 500, maxBytes = 4 << 20) {
  const out = [];
  let cur = [], size = 0;
  for (const e of entries) {
    const s = e.content ? e.content.length : 0;
    if (cur.length && (cur.length >= maxEntries || size + s > maxBytes)) { out.push(cur); cur = []; size = 0; }
    cur.push(e); size += s;
  }
  if (cur.length) out.push(cur);
  return out;
}
