import { createCipheriv, createHash, randomBytes } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import { ENVELOPE_ALGORITHM, KeyError, RelayKey, decryptOrNull, looksLikeEnvelope, parseEnvelope } from './key.ts';

describe('RelayKey', () => {
  it('validates key length', () => {
    expect(() => RelayKey.fromBase64('abc')).toThrow();
    expect(() => RelayKey.fromBase64(Buffer.alloc(16).toString('base64'))).toThrow();
    expect(RelayKey.fromBase64(` ${Buffer.alloc(32, 1).toString('base64')}\n`).raw.length).toBe(32);
  });

  it('decrypts envelopes produced like the Android app', async () => {
    const raw = randomBytes(32);
    const iv = randomBytes(12);
    const cipher = createCipheriv('aes-256-gcm', raw, iv);
    const ciphertext = Buffer.concat([cipher.update('Relatório.pdf', 'utf8'), cipher.final(), cipher.getAuthTag()]);
    const envelope = `{"version":1,"algorithm":"AES-256-GCM","iv":"${iv.toString('base64')}","ciphertext":"${ciphertext.toString('base64')}"}`;
    const key = RelayKey.fromBase64(raw.toString('base64'));
    expect(await key.decryptText(envelope)).toBe('Relatório.pdf');
  });

  it('round trips text and reports fingerprint like the app', async () => {
    const key = RelayKey.generate();
    const envelope = await key.encryptText('olá', 2);
    expect(looksLikeEnvelope(envelope)).toBe(true);
    expect(JSON.parse(envelope).version).toBe(2);
    expect(await key.decryptText(envelope)).toBe('olá');
    const expected = createHash('sha256').update(key.raw).digest().subarray(0, 8).toString('hex').toUpperCase().match(/../g)!.join(':');
    expect(await key.fingerprint()).toBe(expected);
  });

  it('decryptOrNull handles plain text, missing key and wrong key', async () => {
    const key = RelayKey.generate();
    const envelope = await key.encryptText('x');
    expect(await decryptOrNull(key, 'plain')).toBe('plain');
    expect(await decryptOrNull(null, envelope)).toBeNull();
    expect(await decryptOrNull(RelayKey.generate(), envelope)).toBeNull();
    expect(await decryptOrNull(key, envelope)).toBe('x');
  });
});

describe('RelayKey errors and helpers', () => {
  it('rejects invalid base64 with a KeyError', () => {
    expect(() => RelayKey.fromBase64('não é base64!')).toThrow(KeyError);
    expect(() => RelayKey.fromBase64('')).toThrow('32 bytes');
  });

  it('copies raw bytes in fromRaw', () => {
    const raw = new Uint8Array(32).fill(5);
    const key = RelayKey.fromRaw(raw);
    raw.fill(0);
    expect(key.raw[0]).toBe(5);
    expect(key.encoded).toBe(Buffer.alloc(32, 5).toString('base64'));
  });

  it('generates distinct keys', () => {
    expect(RelayKey.generate().encoded).not.toBe(RelayKey.generate().encoded);
  });

  it('uses a fresh iv for each encryption', async () => {
    const key = RelayKey.generate();
    const first = JSON.parse(await key.encryptText('mesmo'));
    const second = JSON.parse(await key.encryptText('mesmo'));
    expect(first.iv).not.toBe(second.iv);
    expect(first.algorithm).toBe(ENVELOPE_ALGORITHM);
    expect(first.version).toBe(1);
  });

  it('round trips binary payloads', async () => {
    const key = RelayKey.generate();
    const plain = new Uint8Array(randomBytes(300));
    expect(await key.decryptBytes(await key.encryptBytes(plain))).toEqual(plain);
  });

  it('throws KeyError for invalid envelopes and wrong keys', async () => {
    const key = RelayKey.generate();
    await expect(key.decryptText('texto')).rejects.toThrow('Envelope criptografado inválido.');
    await expect(RelayKey.generate().decryptText(await key.encryptText('x'))).rejects.toThrow(KeyError);
  });
});

describe('envelope parsing', () => {
  it('detects envelopes by shape', () => {
    expect(looksLikeEnvelope('{"algorithm":"A","iv":"x","ciphertext":"y"}')).toBe(true);
    expect(looksLikeEnvelope('  {"algorithm":"A","iv":"x","ciphertext":"y"}\n')).toBe(true);
    expect(looksLikeEnvelope('{"iv":"x","ciphertext":"y"}')).toBe(false);
    expect(looksLikeEnvelope('"algorithm" "iv" "ciphertext"')).toBe(false);
    expect(looksLikeEnvelope('')).toBe(false);
    expect(looksLikeEnvelope(null)).toBe(false);
    expect(looksLikeEnvelope(undefined)).toBe(false);
  });

  it('fills defaults for version and algorithm', () => {
    expect(parseEnvelope('{"algorithm":"X","iv":"aa","ciphertext":"bb"}')).toEqual({ version: 1, algorithm: 'X', iv: 'aa', ciphertext: 'bb' });
    expect(parseEnvelope('{"version":3,"algorithm":null,"iv":"aa","ciphertext":"bb"}')).toEqual({ version: 3, algorithm: ENVELOPE_ALGORITHM, iv: 'aa', ciphertext: 'bb' });
  });

  it('returns null for malformed envelopes', () => {
    expect(parseEnvelope('{"algorithm":"X","iv":1,"ciphertext":"bb"}')).toBeNull();
    expect(parseEnvelope('{"algorithm":"X","iv":"a","ciphertext":"b",}')).toBeNull();
    expect(parseEnvelope('plain')).toBeNull();
    expect(parseEnvelope(null)).toBeNull();
  });

  it('decryptOrNull keeps empty values as they are', async () => {
    const key = RelayKey.generate();
    expect(await decryptOrNull(key, null)).toBeNull();
    expect(await decryptOrNull(key, undefined)).toBeNull();
    expect(await decryptOrNull(key, '')).toBe('');
    expect(await decryptOrNull(key, '   ')).toBe('   ');
  });
});
