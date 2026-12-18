import test from 'node:test';
import assert from 'node:assert/strict';
import { base32, unbase32, hotp, verifyTotp, stepOf, newSecret, otpauthUri } from '../zestest/totp.js';

// RFC 6238 appendix B, SHA-1, secret "12345678901234567890" (last 6 digits of the 8-digit vectors)
const RAW = new TextEncoder().encode('12345678901234567890'); // public RFC test key, not a real secret
const SECRET = base32(RAW);
test('RFC 6238 test vectors', async () => {
  assert.deepEqual(unbase32(SECRET), RAW); // the base32 form decodes back to the RFC key
  for (const [t, code] of [[59, '287082'], [1111111109, '081804'], [1111111111, '050471'], [1234567890, '005924'], [2000000000, '279037']])
    assert.equal(await hotp(SECRET, Math.floor(t / 30)), code, 'time ' + t);
});

test('base32 round trip, and a bad secret is refused', () => {
  const u = crypto.getRandomValues(new Uint8Array(20));
  assert.deepEqual(unbase32(base32(u)), u);
  assert.throws(() => unbase32('not*base32'));
  assert.match(newSecret(), /^[A-Z2-7]{32}$/);
});

test('verifyTotp accepts the current code and one step of drift, nothing else', async () => {
  const now = 1_700_000_000_000, s = stepOf(now);
  assert.equal(await verifyTotp(SECRET, await hotp(SECRET, s), now), s);
  assert.equal(await verifyTotp(SECRET, await hotp(SECRET, s - 1), now), s - 1);
  assert.equal(await verifyTotp(SECRET, await hotp(SECRET, s + 1), now), s + 1);
  assert.equal(await verifyTotp(SECRET, await hotp(SECRET, s + 3), now), null);
  for (const bad of ['', 'abcdef', '12345', '1234567', null, undefined]) assert.equal(await verifyTotp(SECRET, bad, now), null);
});

test('otpauth link carries the secret and issuer', () => {
  const u = otpauthUri('ABC234');
  assert.match(u, /^otpauth:\/\/totp\/Project%20Zest:admin\?secret=ABC234&issuer=Project%20Zest/);
});
