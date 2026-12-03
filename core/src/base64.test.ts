import { randomBytes } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import { base64ToBytes, bytesToBase64, concatBytes, fromUtf8, utf8 } from './base64.ts';

describe('base64', () => {
  it('matches Buffer for small and large inputs', () => {
    for (const size of [0, 1, 2, 3, 100, 0x8000, 0x8000 + 1, 200_000]) {
      const bytes = randomBytes(size);
      const encoded = bytesToBase64(bytes);
      expect(encoded).toBe(bytes.toString('base64'));
      expect(Buffer.from(base64ToBytes(encoded))).toEqual(bytes);
    }
  });

  it('ignores whitespace when decoding', () => {
    expect(fromUtf8(base64ToBytes(' b2zD\n\toQ== '))).toBe('olá');
  });

  it('rejects invalid input', () => {
    expect(() => base64ToBytes('@@@')).toThrow();
  });
});

describe('utf8', () => {
  it('round trips multi-byte text', () => {
    const text = 'Transferências 📁 ção';
    expect(utf8(text)).toEqual(new Uint8Array(Buffer.from(text, 'utf8')));
    expect(fromUtf8(utf8(text))).toBe(text);
  });
});

describe('concatBytes', () => {
  it('joins parts in order', () => {
    expect(concatBytes([Uint8Array.of(1, 2), new Uint8Array(0), Uint8Array.of(3)])).toEqual(Uint8Array.of(1, 2, 3));
    expect(concatBytes([])).toEqual(new Uint8Array(0));
  });

  it('respects subarray offsets', () => {
    const source = Uint8Array.of(9, 8, 7, 6);
    expect(concatBytes([source.subarray(1, 3)])).toEqual(Uint8Array.of(8, 7));
  });
});
