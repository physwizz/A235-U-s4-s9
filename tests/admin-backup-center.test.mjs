import test from 'node:test';
import assert from 'node:assert/strict';
import { webcrypto } from 'node:crypto';
import { createEnvelope, verifyEnvelope, compareEnvelopes } from '../admin-backup-center-core.js';

globalThis.crypto ||= webcrypto;
const payload = (releases) => ({ releases, suggestions: [] });

test('backup center creates and verifies a checksummed envelope', async () => {
  const envelope = await createEnvelope(payload([{ id: 'a', name: 'A', url: 'https://example.com/a' }]), '2026-12-04T00:00:00.000Z');
  assert.equal(envelope.format, 'project-zest-admin-backup');
  assert.equal((await verifyEnvelope(envelope)).releases, 1);
});

test('backup center rejects tampered payloads', async () => {
  const envelope = await createEnvelope(payload([{ name: 'A', url: 'https://example.com/a' }]));
  envelope.payload.releases[0].name = 'Changed';
  await assert.rejects(() => verifyEnvelope(envelope), /checksum_mismatch/);
});

test('backup center rejects non-HTTPS release URLs', async () => {
  await assert.rejects(() => createEnvelope(payload([{ name: 'A', url: 'http://example.com/a' }])), /invalid_release/);
});

test('backup comparison counts additions, removals, changes and unchanged rows', async () => {
  const a = await createEnvelope(payload([
    { id: 'same', name: 'Same', url: 'https://example.com/same' },
    { id: 'change', name: 'Old', url: 'https://example.com/old' },
    { id: 'remove', name: 'Remove', url: 'https://example.com/remove' },
  ]));
  const b = await createEnvelope(payload([
    { id: 'same', name: 'Same', url: 'https://example.com/same' },
    { id: 'change', name: 'New', url: 'https://example.com/new' },
    { id: 'add', name: 'Add', url: 'https://example.com/add' },
  ]));
  assert.deepEqual(compareEnvelopes(a, b), { added: 1, removed: 1, changed: 1, unchanged: 1, leftCount: 3, rightCount: 3 });
});
