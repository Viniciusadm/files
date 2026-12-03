import { describe, expect, it, vi } from 'vitest';
import { ApiClient, ApiError, normalizeBaseUrl } from './api.ts';

interface Call {
  url: string;
  method: string;
  headers: Record<string, string>;
  body: unknown;
}

function client(responses: Array<Response | Error>, options: Partial<ConstructorParameters<typeof ApiClient>[0]> = {}) {
  const calls: Call[] = [];
  const fetchImpl: typeof fetch = async (input, init) => {
    calls.push({ url: String(input), method: init?.method ?? 'GET', headers: init?.headers as Record<string, string>, body: init?.body });
    const next = responses.shift();
    if (!next) throw new Error('sem resposta');
    if (next instanceof Error) throw next;
    return next;
  };
  return { api: new ApiClient({ baseUrl: 'https://relay.test', fetch: fetchImpl, ...options }), calls };
}

function json(status: number, payload: unknown, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(payload), { status, headers });
}

describe('normalizeBaseUrl', () => {
  it('adds scheme, strips trailing slashes and appends /api/', () => {
    expect(normalizeBaseUrl('relay.test')).toBe('https://relay.test/api/');
    expect(normalizeBaseUrl('  http://relay.test/  ')).toBe('http://relay.test/api/');
    expect(normalizeBaseUrl('https://relay.test/api')).toBe('https://relay.test/api/');
    expect(normalizeBaseUrl('https://relay.test/api///')).toBe('https://relay.test/api/');
    expect(normalizeBaseUrl('HTTPS://relay.test/sub')).toBe('HTTPS://relay.test/sub/api/');
  });
});

describe('ApiClient.url', () => {
  const { api } = client([]);

  it('resolves paths relative to the api root', () => {
    expect(api.url('channels')).toBe('https://relay.test/api/channels');
    expect(api.url('/channels')).toBe('https://relay.test/api/channels');
    expect(api.url('/api/attachments/1/download')).toBe('https://relay.test/api/attachments/1/download');
    expect(api.url('api/messages')).toBe('https://relay.test/api/messages');
  });

  it('skips empty query values', () => {
    const url = new URL(api.url('messages/sync', { since: null, cursor: undefined, empty: '', limit: 500, q: 'a b' }));
    expect([...url.searchParams.entries()]).toEqual([['limit', '500'], ['q', 'a b']]);
  });
});

describe('ApiClient.headers', () => {
  it('sends the right credential header', () => {
    expect(client([]).api.headers()).toEqual({ Accept: 'application/json' });
    expect(client([], { credentials: { kind: 'bearer', token: 't' } }).api.headers().Authorization).toBe('Bearer t');
    const apiToken = client([], { credentials: { kind: 'apiToken', token: 'manage_x' } }).api.headers({ 'X-Extra': '1' });
    expect(apiToken).toEqual({ Accept: 'application/json', 'X-Extra': '1', 'X-API-Token': 'manage_x' });
  });
});

describe('ApiClient.request', () => {
  it('unwraps the body and sends json', async () => {
    const { api, calls } = client([json(200, { success: true, body: { id: 1 } })]);
    expect(await api.post('folders', { name: 'x' })).toEqual({ id: 1 });
    expect(calls[0]).toMatchObject({ method: 'POST', body: '{"name":"x"}' });
    expect(calls[0]!.headers['Content-Type']).toBe('application/json');
  });

  it('sends an empty object for post and patch without body', async () => {
    const { api, calls } = client([json(200, { body: null }), json(200, { body: null })]);
    await api.post('logout');
    await api.patch('messages/1/favorite');
    expect(calls.map((call) => [call.method, call.body])).toEqual([['POST', '{}'], ['PATCH', '{}']]);
  });

  it('sends form data without forcing a content type', async () => {
    const { api, calls } = client([json(200, { body: 'ok' })]);
    const form = new FormData();
    form.append('a', '1');
    await api.request('POST', 'messages', { form });
    expect(calls[0]!.body).toBe(form);
    expect(calls[0]!.headers['Content-Type']).toBeUndefined();
  });

  it('uses the first validation message', async () => {
    const { api } = client([json(422, { success: false, message: 'Dados inválidos', error: { name: ['O nome é obrigatório.', 'outro'] } })]);
    const error = await api.get('x').catch((reason: unknown) => reason);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).message).toBe('O nome é obrigatório.');
    expect((error as ApiError).status).toBe(422);
    expect((error as ApiError).details).toEqual({ name: ['O nome é obrigatório.', 'outro'] });
  });

  it('finds nested validation messages and falls back to message or status', async () => {
    const nested = client([json(422, { error: { files: { 0: ['Muito grande.'] } } })]);
    await expect(nested.api.get('x')).rejects.toThrow('Muito grande.');
    const plain = client([json(400, { message: 'Requisição ruim' })]);
    await expect(plain.api.get('x')).rejects.toThrow('Requisição ruim');
    const bare = client([new Response('<html>', { status: 500 })], { maxRetries: 0 });
    await expect(bare.api.get('x')).rejects.toThrow('Erro 500 no servidor.');
  });

  it('treats success false as an error even with status 200', async () => {
    const { api } = client([json(200, { success: false, message: 'Falhou' })]);
    await expect(api.get('x')).rejects.toMatchObject({ message: 'Falhou', status: 200 });
  });

  it('returns undefined when a successful response has no json', async () => {
    const { api } = client([new Response(null, { status: 204 })]);
    expect(await api.delete('x')).toBeUndefined();
  });

  it('calls onUnauthorized on 401', async () => {
    const onUnauthorized = vi.fn();
    const { api } = client([json(401, { message: 'Unauthenticated.' })], { onUnauthorized });
    await expect(api.get('x')).rejects.toMatchObject({ status: 401 });
    expect(onUnauthorized).toHaveBeenCalledOnce();
  });
});

describe('ApiClient retries', () => {
  it('retries retryable statuses honoring Retry-After', async () => {
    const { api, calls } = client([
      json(503, {}, { 'Retry-After': '0' }),
      json(429, {}, { 'Retry-After': '0' }),
      json(200, { body: 'ok' }),
    ]);
    expect(await api.get('x')).toBe('ok');
    expect(calls).toHaveLength(3);
  });

  it('returns the last retryable response after maxRetries', async () => {
    const { api, calls } = client([json(502, {}, { 'Retry-After': '0' }), json(502, { message: 'Bad gateway' })], { maxRetries: 1 });
    await expect(api.get('x')).rejects.toMatchObject({ status: 502, message: 'Bad gateway' });
    expect(calls).toHaveLength(2);
  });

  it('does not retry other errors', async () => {
    const { api, calls } = client([json(500, { message: 'boom' })]);
    await expect(api.get('x')).rejects.toThrow('boom');
    expect(calls).toHaveLength(1);
  });

  it('wraps network failures in a status 0 ApiError', async () => {
    const { api } = client([new TypeError('fetch failed')], { maxRetries: 0 });
    const error = (await api.get('x').catch((reason: unknown) => reason)) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error.isNetwork).toBe(true);
    expect(error.details).toBeInstanceOf(TypeError);
  });

  it('retries network failures before giving up', async () => {
    vi.useFakeTimers();
    try {
      const { api, calls } = client([new TypeError('fetch failed'), json(200, { body: 1 })], { maxRetries: 2 });
      const pending = api.get('x');
      await vi.runAllTimersAsync();
      expect(await pending).toBe(1);
      expect(calls).toHaveLength(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('rethrows the original error when aborted', async () => {
    const controller = new AbortController();
    const abort = new DOMException('cancelado', 'AbortError');
    const { api } = client([abort]);
    controller.abort();
    await expect(api.get('x', undefined, controller.signal)).rejects.toBe(abort);
  });

  it('stops waiting between retries when aborted', async () => {
    const controller = new AbortController();
    const { api } = client([json(503, {}, { 'Retry-After': '20' })]);
    const pending = api.get('x', undefined, controller.signal);
    setTimeout(() => controller.abort(new Error('parou')), 10);
    await expect(pending).rejects.toThrow('parou');
  });
});
