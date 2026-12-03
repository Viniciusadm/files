import { describe, expect, it } from 'vitest';
import { ApiClient } from './api.ts';
import { createApiToken, listApiTokens, login, logout, revokeApiToken } from './session.ts';

function recorder(body: unknown = null, status = 200) {
  const calls: Array<{ method: string; url: string; body: unknown; headers: Record<string, string> }> = [];
  const fetchImpl: typeof fetch = async (input, init) => {
    calls.push({ method: init?.method ?? 'GET', url: String(input), body: init?.body ? JSON.parse(String(init.body)) : undefined, headers: init?.headers as Record<string, string> });
    return new Response(JSON.stringify({ success: status < 400, body, message: 'falhou' }), { status });
  };
  return { calls, fetchImpl };
}

describe('session', () => {
  it('logs in with a trimmed email without credentials', async () => {
    const { calls, fetchImpl } = recorder({ token: 't', user: null });
    expect(await login('relay.test', '  eu@exemplo.com ', ' senha ', fetchImpl)).toEqual({ token: 't', user: null });
    expect(calls[0]).toMatchObject({ method: 'POST', url: 'https://relay.test/api/auth/login', body: { email: 'eu@exemplo.com', password: ' senha ' } });
    expect(calls[0]!.headers.Authorization).toBeUndefined();
  });

  it('does not retry a failed login more than once', async () => {
    const { calls, fetchImpl } = recorder(null, 503);
    await expect(login('relay.test', 'a', 'b', fetchImpl)).rejects.toMatchObject({ status: 503 });
    expect(calls.length).toBeLessThanOrEqual(2);
  }, 10_000);

  it('creates tokens with the files scope and a bounded name', async () => {
    const { calls, fetchImpl } = recorder({ id: '1', name: 'n', plainTextToken: 'manage_x' });
    const api = new ApiClient({ baseUrl: 'relay.test', fetch: fetchImpl });
    expect((await createApiToken(api, 'n'.repeat(300))).plainTextToken).toBe('manage_x');
    expect(calls[0]!.body).toEqual({ name: 'n'.repeat(120), scopes: ['files'] });
  });

  it('lists, revokes and logs out on the right endpoints', async () => {
    const { calls, fetchImpl } = recorder([]);
    const api = new ApiClient({ baseUrl: 'relay.test', fetch: fetchImpl });
    await listApiTokens(api);
    await revokeApiToken(api, '7');
    await logout(api);
    expect(calls.map((call) => `${call.method} ${new URL(call.url).pathname}`)).toEqual([
      'GET /api/user/api-tokens',
      'DELETE /api/user/api-tokens/7',
      'POST /api/logout',
    ]);
  });
});
