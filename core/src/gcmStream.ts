import { concatBytes } from './base64.ts';
import { keyErrors, type RelayKey } from './key.ts';
import * as wasm from './wasm/index.ts';

export const IV_LENGTH = 12;
export const TAG_LENGTH = 16;
export const GCM_OVERHEAD = IV_LENGTH + TAG_LENGTH;

export class GcmStreamEncryptor {
  private constructor(private readonly inner: wasm.GcmEncryptor) {}

  static async create(key: RelayKey, iv?: Uint8Array): Promise<GcmStreamEncryptor> {
    return new GcmStreamEncryptor(keyErrors(() => new wasm.GcmEncryptor(key.raw, iv ?? null)));
  }

  async update(plain: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
    return new Uint8Array(keyErrors(() => this.inner.update(plain)));
  }

  async final(): Promise<Uint8Array<ArrayBuffer>> {
    try {
      return new Uint8Array(keyErrors(() => this.inner.finish()));
    } finally {
      this.inner.free();
    }
  }
}

export class GcmStreamDecryptor {
  private readonly inner: wasm.GcmDecryptor;

  constructor(key: RelayKey) {
    this.inner = keyErrors(() => new wasm.GcmDecryptor(key.raw));
  }

  async update(chunk: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
    return new Uint8Array(keyErrors(() => this.inner.update(chunk)));
  }

  async final(): Promise<Uint8Array<ArrayBuffer>> {
    try {
      return new Uint8Array(keyErrors(() => this.inner.finish()));
    } finally {
      this.inner.free();
    }
  }
}

export async function encryptFileBytes(key: RelayKey, plain: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
  const encryptor = await GcmStreamEncryptor.create(key);
  return concatBytes([await encryptor.update(plain), await encryptor.final()]);
}

export async function decryptFileBytes(key: RelayKey, cipher: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
  const decryptor = new GcmStreamDecryptor(key);
  return concatBytes([await decryptor.update(cipher), await decryptor.final()]);
}
