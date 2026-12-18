import type { ApiClient } from './api.ts';
import { ApiError } from './api.ts';
import { base64ToBytes, bytesToBase64, fromUtf8, utf8 } from './base64.ts';
import { RelayKey, KeyError, keyErrors } from './key.ts';
import * as wasm from './wasm/index.ts';

const POLL_INTERVAL_MS = 2000;

export interface PairingInfo {
  id: string;
  publicKey: string;
  deviceName: string | null;
  status: 'pending' | 'approved';
  createdAt: string;
  expiresAt: string;
  response?: { publicKey: string; iv: string; ciphertext: string } | null;
}

export async function pairingCode(publicKey: Uint8Array): Promise<string> {
  return wasm.pairingCode(publicKey);
}

export function normalizePairingCode(value: string): string {
  return wasm.normalizePairingCode(value);
}

function sharedAesKey(pair: wasm.PairingKeyPair, peerPublicKey: Uint8Array): RelayKey {
  return RelayKey.fromRaw(keyErrors(() => pair.sharedKey(peerPublicKey)));
}

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(signal.reason);
    const timer = setTimeout(resolve, ms);
    signal?.addEventListener('abort', () => {
      clearTimeout(timer);
      reject(signal.reason);
    }, { once: true });
  });
}

export class PairingRequest {
  private constructor(
    private readonly api: ApiClient,
    private readonly pair: wasm.PairingKeyPair,
    readonly id: string,
    readonly code: string,
    readonly expiresAt: Date,
  ) {}

  static async start(api: ApiClient, deviceName: string): Promise<PairingRequest> {
    const pair = new wasm.PairingKeyPair();
    const publicKey = pair.publicKey();
    const info = await api.post<PairingInfo>('files/pairings', {
      publicKey: bytesToBase64(publicKey),
      deviceName: deviceName.slice(0, 80),
    });
    return new PairingRequest(api, pair, info.id, await pairingCode(publicKey), new Date(info.expiresAt));
  }

  async waitForKey(signal?: AbortSignal): Promise<RelayKey> {
    for (;;) {
      if (Date.now() > this.expiresAt.getTime()) throw new KeyError('O código expirou. Gere um novo.');
      let info: PairingInfo;
      try {
        info = await this.api.get<PairingInfo>(`files/pairings/${this.id}`, undefined, signal);
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) throw new KeyError('O código expirou ou foi cancelado. Gere um novo.');
        throw error;
      }
      if (info.status === 'approved' && info.response) {
        const shared = sharedAesKey(this.pair, base64ToBytes(info.response.publicKey));
        const envelope = JSON.stringify({ version: 1, algorithm: 'AES-256-GCM', iv: info.response.iv, ciphertext: info.response.ciphertext });
        return RelayKey.fromBase64(fromUtf8(await shared.decryptBytes(envelope)));
      }
      await sleep(POLL_INTERVAL_MS, signal);
    }
  }

  async cancel(): Promise<void> {
    await this.api.delete(`files/pairings/${this.id}`).catch(() => undefined);
  }
}

export async function approvePairing(api: ApiClient, key: RelayKey, typedCode: string): Promise<void> {
  const pending = await api.get<PairingInfo>('files/pairings/pending');
  const desktopKey = base64ToBytes(pending.publicKey);
  if ((await pairingCode(desktopKey)) !== normalizePairingCode(typedCode)) {
    throw new KeyError('O código não confere com o pedido pendente.');
  }
  const pair = new wasm.PairingKeyPair();
  const shared = sharedAesKey(pair, desktopKey);
  const envelope = JSON.parse(await shared.encryptBytes(utf8(key.encoded))) as { iv: string; ciphertext: string };
  await api.post(`files/pairings/${pending.id}/approve`, {
    publicKey: bytesToBase64(pair.publicKey()),
    iv: envelope.iv,
    ciphertext: envelope.ciphertext,
  });
}
