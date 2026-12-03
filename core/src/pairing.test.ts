import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ApiClient } from './api.ts';
import { KeyError, RelayKey } from './key.ts';
import { PairingRequest, approvePairing, normalizePairingCode, pairingCode, type PairingInfo } from './pairing.ts';

function fakeServer() {
  let pairing: PairingInfo | null = null;
  const respond = (status: number, body: unknown) => new Response(JSON.stringify({ success: status < 400, body, message: 'x' }), { status });
  const fetchImpl: typeof fetch = async (input, init) => {
    const url = new URL(String(input));
    const path = url.pathname.replace(/^\/api\//, '');
    const method = init?.method ?? 'GET';
    const json = init?.body ? JSON.parse(String(init.body)) : {};
    if (method === 'POST' && path === 'files/pairings') {
      pairing = { id: 'p1', publicKey: json.publicKey, deviceName: json.deviceName, status: 'pending', createdAt: '', expiresAt: new Date(Date.now() + 60_000).toISOString(), response: null };
      return respond(201, pairing);
    }
    if (method === 'GET' && path === 'files/pairings/pending') {
      return pairing && pairing.status === 'pending' ? respond(200, pairing) : respond(404, null);
    }
    if (method === 'POST' && path === 'files/pairings/p1/approve' && pairing) {
      pairing = { ...pairing, status: 'approved', response: json };
      return respond(200, pairing);
    }
    if (method === 'GET' && path === 'files/pairings/p1' && pairing) {
      return respond(200, pairing);
    }
    return respond(404, null);
  };
  return new ApiClient({ baseUrl: 'http://fake.test', fetch: fetchImpl });
}

describe('pairing', () => {
  it('transfers the exact key string through ECDH', async () => {
    const api = fakeServer();
    const phoneKey = RelayKey.generate();
    const request = await PairingRequest.start(api, 'notebook');
    expect(request.code).toMatch(/^[0-9A-Z]{5}-[0-9A-Z]{5}$/);
    await expect(approvePairing(api, phoneKey, 'AAAAA-AAAAA')).rejects.toThrow();
    await approvePairing(api, phoneKey, request.code.toLowerCase().replace('-', ' '));
    const received = await request.waitForKey();
    expect(received.encoded).toBe(phoneKey.encoded);
  });

  it('produces stable codes and normalizes typing mistakes', async () => {
    const bytes = new Uint8Array(65).fill(7);
    expect(await pairingCode(bytes)).toBe(await pairingCode(bytes.slice()));
    expect(normalizePairingCode('ab1o2 il3x9')).toBe('AB102-113X9');
  });
});

function hex(value: string): Uint8Array<ArrayBuffer> {
  return Uint8Array.from(value.match(/../g)!.map((byte) => parseInt(byte, 16)));
}

function stubApi(handler: (method: string, path: string) => Response): ApiClient {
  const fetchImpl: typeof fetch = async (input, init) => handler(init?.method ?? 'GET', new URL(String(input)).pathname.replace(/^\/api\//, ''));
  return new ApiClient({ baseUrl: 'http://fake.test', fetch: fetchImpl, maxRetries: 0 });
}

const respond = (status: number, body: unknown) => new Response(JSON.stringify({ success: status < 400, body }), { status });

describe('pairing vectors', () => {
  const vectors = JSON.parse(readFileSync(new URL('../vec.json', import.meta.url), 'utf8')) as Record<string, string>;

  it('matches the codes computed by the Android app', async () => {
    expect(await pairingCode(hex(vectors.desktopRaw!))).toBe(vectors.code);
    expect(await pairingCode(new Uint8Array(65).fill(7))).toBe(vectors.code7);
  });

  it('derives the same shared AES key as the phone', async () => {
    const phone = await crypto.subtle.importKey('pkcs8', hex(vectors.phonePkcs8!), { name: 'ECDH', namedCurve: 'P-256' }, false, ['deriveBits']);
    const desktop = await crypto.subtle.importKey('raw', hex(vectors.desktopRaw!), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const secret = await crypto.subtle.deriveBits({ name: 'ECDH', public: desktop }, phone, 256);
    const shared = new Uint8Array(await crypto.subtle.digest('SHA-256', secret));
    expect(Buffer.from(shared).toString('hex')).toBe(vectors.shared);
  });
});

describe('normalizePairingCode', () => {
  it('keeps partial input without a dash', () => {
    expect(normalizePairingCode('abc')).toBe('ABC');
    expect(normalizePairingCode('')).toBe('');
    expect(normalizePairingCode('ABCDE-FGHJKM')).toBe('ABCDEFGHJKM');
  });

  it('maps ambiguous letters to digits', () => {
    expect(normalizePairingCode('oOiIl-LxXxX')).toBe('00111-1XXXX');
  });
});

describe('PairingRequest', () => {
  it('truncates long device names', async () => {
    let sent = '';
    const fetchImpl: typeof fetch = async (_input, init) => {
      sent = JSON.parse(String(init?.body)).deviceName;
      return respond(201, { id: 'p9', expiresAt: new Date(Date.now() + 1000).toISOString() });
    };
    const request = await PairingRequest.start(new ApiClient({ baseUrl: 'http://fake.test', fetch: fetchImpl }), 'x'.repeat(200));
    expect(sent).toHaveLength(80);
    expect(request.id).toBe('p9');
  });

  it('fails when the code has expired', async () => {
    const api = stubApi((method) => respond(method === 'POST' ? 201 : 200, { id: 'p1', expiresAt: new Date(Date.now() - 1000).toISOString(), status: 'pending' }));
    const request = await PairingRequest.start(api, 'pc');
    await expect(request.waitForKey()).rejects.toThrow('O código expirou. Gere um novo.');
  });

  it('turns a 404 into a KeyError', async () => {
    const api = stubApi((method) => (method === 'POST' ? respond(201, { id: 'p1', expiresAt: new Date(Date.now() + 60_000).toISOString() }) : respond(404, null)));
    const request = await PairingRequest.start(api, 'pc');
    const error = await request.waitForKey().catch((reason: unknown) => reason);
    expect(error).toBeInstanceOf(KeyError);
    expect((error as Error).message).toContain('cancelado');
  });

  it('propagates other server errors', async () => {
    const api = stubApi((method) => (method === 'POST' ? respond(201, { id: 'p1', expiresAt: new Date(Date.now() + 60_000).toISOString() }) : respond(500, null)));
    const request = await PairingRequest.start(api, 'pc');
    await expect(request.waitForKey()).rejects.toMatchObject({ status: 500 });
  });

  it('stops polling when aborted', async () => {
    const api = stubApi((method) => respond(method === 'POST' ? 201 : 200, { id: 'p1', status: 'pending', expiresAt: new Date(Date.now() + 60_000).toISOString() }));
    const request = await PairingRequest.start(api, 'pc');
    const controller = new AbortController();
    const pending = request.waitForKey(controller.signal);
    setTimeout(() => controller.abort(new Error('cancelado pelo usuário')), 20);
    await expect(pending).rejects.toThrow('cancelado pelo usuário');
  });

  it('cancel swallows errors', async () => {
    const paths: string[] = [];
    const api = stubApi((method, path) => {
      paths.push(`${method} ${path}`);
      return method === 'POST' ? respond(201, { id: 'p1', expiresAt: new Date().toISOString() }) : respond(500, null);
    });
    const request = await PairingRequest.start(api, 'pc');
    await expect(request.cancel()).resolves.toBeUndefined();
    expect(paths).toContain('DELETE files/pairings/p1');
  });
});
