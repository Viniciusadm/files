import { bytesToBase64, fromUtf8, utf8 } from './base64.ts';
import * as wasm from './wasm/index.ts';

export const ENVELOPE_ALGORITHM = 'AES-256-GCM';

export interface Envelope {
  version: number;
  algorithm: string;
  iv: string;
  ciphertext: string;
}

export class KeyError extends Error {}

export function keyErrors<T>(action: () => T): T {
  try {
    return action();
  } catch (error) {
    if (error instanceof KeyError) throw error;
    throw new KeyError(error instanceof Error ? error.message : String(error));
  }
}

export class RelayKey {
  readonly raw: Uint8Array<ArrayBuffer>;
  readonly encoded: string;

  private constructor(raw: Uint8Array<ArrayBuffer>, encoded: string) {
    this.raw = raw;
    this.encoded = encoded;
  }

  static fromBase64(value: string): RelayKey {
    const encoded = value.trim();
    const raw = keyErrors(() => wasm.decodeKey(encoded));
    return new RelayKey(new Uint8Array(raw), encoded);
  }

  static fromRaw(raw: Uint8Array): RelayKey {
    const copy = new Uint8Array(raw);
    return RelayKey.fromBase64(bytesToBase64(copy));
  }

  static generate(): RelayKey {
    return RelayKey.fromRaw(wasm.randomBytes(32));
  }

  async fingerprint(): Promise<string> {
    return wasm.fingerprint(this.raw);
  }

  async encryptBytes(plain: Uint8Array, version = 1): Promise<string> {
    return keyErrors(() => wasm.encryptEnvelope(this.raw, plain, version));
  }

  encryptText(value: string, version = 1): Promise<string> {
    return this.encryptBytes(utf8(value), version);
  }

  async decryptBytes(envelopeJson: string): Promise<Uint8Array<ArrayBuffer>> {
    return new Uint8Array(keyErrors(() => wasm.decryptEnvelope(this.raw, envelopeJson)));
  }

  async decryptText(envelopeJson: string): Promise<string> {
    return fromUtf8(await this.decryptBytes(envelopeJson));
  }
}

export function parseEnvelope(value: string | null | undefined): Envelope | null {
  if (value == null) return null;
  const parsed = wasm.parseEnvelope(value);
  return parsed === undefined ? null : (JSON.parse(parsed) as Envelope);
}

export function looksLikeEnvelope(value: string | null | undefined): boolean {
  return value != null && wasm.looksLikeEnvelope(value);
}

export async function decryptOrNull(key: RelayKey | null, value: string | null | undefined): Promise<string | null> {
  if (value == null || value.trim() === '') return value ?? null;
  if (!looksLikeEnvelope(value)) return value;
  if (!key) return null;
  try {
    return await key.decryptText(value);
  } catch {
    return null;
  }
}
