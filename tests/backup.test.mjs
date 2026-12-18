import test from 'node:test';
import assert from 'node:assert/strict';
import { backupToR2 } from '../zestest/backup.js';
import { decryptBackup, encryptBackup } from '../zestest/backup-crypto.js';
import { toBulk } from '../tools/restore-backup.mjs';
import { fakeKV } from './fake-kv.mjs';

function fakeR2() {
  const o = new Map();
  return {
    o,
    async head(k) { return o.has(k) ? {} : null; },
    async put(k, v) { o.set(k, v); },
    async list({ prefix = '' } = {}) { return { objects: [...o.keys()].filter((k) => k.startsWith(prefix)).map((key) => ({ key })), truncated: false }; },
    async delete(ks) { for (const k of [].concat(ks)) o.delete(k); },
  };
}

test('does nothing without an R2 binding', async () => {
  assert.deepEqual(await backupToR2({ ZEST: fakeKV() }), { skipped: 'no BACKUP binding' });
});

test('saves real data, skips temporary keys, only once a day', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('rel:1', '{"name":"v1"}'); await ZEST.put('sug:1', 'hi'); await ZEST.put('dlcnt:1', '5');
  await ZEST.put('rl:1.2.3.4', '3'); await ZEST.put('sess:abc', 'x'); await ZEST.put('mem:1:2', 'x');
  const day = new Date('2026-12-02T10:00:00Z');
  const r = await backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, day);
  assert.equal(r.keys, 3);
  const file = await decryptBackup('k'.repeat(32), BACKUP.o.get('backup/zest-2026-12-02.json'));
  assert.deepEqual(Object.keys(file.kv).sort(), ['dlcnt:1', 'rel:1', 'sug:1']);
  assert.deepEqual(await backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, day), { skipped: 'already done today' });
});

test('keeps only the newest 14 files', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('rel:1', '1');
  for (let d = 1; d <= 20; d++) await backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, new Date(Date.UTC(2026, 10, d, 5)));
  assert.equal(BACKUP.o.size, 14);
  assert.ok(BACKUP.o.has('backup/zest-2026-11-20.json'));
  assert.ok(!BACKUP.o.has('backup/zest-2026-11-06.json'));
});

test('the file in R2 is encrypted: no readable keys or values, wrong key refused, restore file is correct', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('vapid:v2', '{"pub":"PUBKEY","jwk":{"d":"PRIVATE-SECRET-VALUE"}}');
  await ZEST.put('rel:1', '{"name":"v1"}');
  await backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, new Date('2026-12-02T10:00:00Z'));
  const text = BACKUP.o.get('backup/zest-2026-12-02.json');
  assert.ok(!text.includes('PRIVATE-SECRET-VALUE') && !text.includes('vapid') && !text.includes('rel:1'));
  await assert.rejects(decryptBackup('x'.repeat(32), text), /authentication failed/);
  await assert.rejects(decryptBackup('', text), /BACKUP_KEY/);
  const rows = await toBulk(text, 'k'.repeat(32));
  assert.deepEqual(rows.map((r) => r.key).sort(), ['rel:1', 'vapid:v2']);
  assert.equal(rows.find((r) => r.key === 'rel:1').value, '{"name":"v1"}');
});

test('old plain backups can still be restored, and encrypt/decrypt round-trips', async () => {
  const plain = JSON.stringify({ date: 'x', count: 1, kv: { 'rel:1': 'a' } });
  await assert.rejects(toBulk(plain, ''), /unencrypted legacy backup refused/);
  assert.deepEqual(await toBulk(plain, '', [], { allowLegacyPlain: true }), [{ key: 'rel:1', value: 'a' }]);
  assert.equal(JSON.stringify(await decryptBackup('s'.repeat(40), await encryptBackup('s'.repeat(40), plain))), plain);
});


test('backup encryption requires a dedicated strong BACKUP_KEY and never writes plaintext', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('rel:1', 'safe');
  await assert.rejects(backupToR2({ ZEST, BACKUP, ADMIN_PASSWORD: 'long-password' }, new Date('2026-12-04T10:00:00Z')), /BACKUP_KEY/);
  assert.equal(BACKUP.o.size, 0);
});

test('backup key rotation: current key encrypts, previous key can decrypt during migration', async () => {
  const oldKey = 'o'.repeat(40), newKey = 'n'.repeat(40);
  const encrypted = await encryptBackup(newKey, JSON.stringify({ date: 'x', count: 1, kv: { 'rel:1': 'a' } }));
  assert.deepEqual(await decryptBackup(newKey, encrypted), { date: 'x', count: 1, kv: { 'rel:1': 'a' } });
  await assert.rejects(decryptBackup(oldKey, encrypted), /authentication failed/);
  assert.deepEqual(await decryptBackup('', encrypted, [newKey]), { date: 'x', count: 1, kv: { 'rel:1': 'a' } });
  const damaged = JSON.parse(encrypted); damaged.data = damaged.data.slice(0, -4) + 'AAAA';
  await assert.rejects(decryptBackup(newKey, JSON.stringify(damaged)), /authentication failed|invalid backup encoding/);
});

test('refuses to publish a truncated backup when persistent KV keys exceed the safety cap', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  for (let i = 0; i < 20001; i++) await ZEST.put(`rel:${i}`, 'v');
  await assert.rejects(backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, new Date('2026-12-03T10:00:00Z')), /exceeds safety limit/);
  assert.equal(BACKUP.o.size, 0);
});

test('does not publish a snapshot if a key disappears while it is being captured', async () => {
  const ZEST = fakeKV(), BACKUP = fakeR2();
  await ZEST.put('rel:1', 'v');
  const originalGet = ZEST.get.bind(ZEST);
  ZEST.get = async () => null;
  await assert.rejects(backupToR2({ ZEST, BACKUP, BACKUP_KEY: 'k'.repeat(32) }, new Date('2026-12-03T10:00:00Z')), /changed during capture/);
  assert.equal(BACKUP.o.size, 0);
  ZEST.get = originalGet;
});

test('restore validator rejects unsupported schema and mismatched key counts', async () => {
  const unsupported = await encryptBackup('k'.repeat(32), JSON.stringify({ format: 'other', version: 9, count: 1, kv: { 'rel:1': 'x' } }));
  await assert.rejects(toBulk(unsupported, 'k'.repeat(32)), /unsupported.*format/);
  const mismatch = await encryptBackup('k'.repeat(32), JSON.stringify({ format: 'project-zest-kv-backup', version: 1, date: '2026-12-03T10:00:00.000Z', count: 2, kv: { 'rel:1': 'x' } }));
  await assert.rejects(toBulk(mismatch, 'k'.repeat(32)), /count does not match/);
});
