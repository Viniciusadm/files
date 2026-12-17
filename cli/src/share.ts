import { ApiError, type ApiClient } from '@relay/core';
import { openAsBlob } from 'node:fs';

export interface PublicLink {
  url: string;
  expiresAt: string;
}

export function publicUrl(baseUrl: string, path: string): string {
  return `${baseUrl.replace(/\/api\/?$/, '')}${path}`;
}

export async function createPublicLink(api: ApiClient, path: string, name: string, mimeType: string | null): Promise<PublicLink> {
  const form = new FormData();
  form.set('name', name);
  form.set('mimeType', mimeType || 'application/octet-stream');
  form.set('file', await openAsBlob(path), 'arquivo');
  try {
    const created = await api.request<{ path: string; expiresAt: string }>('POST', 'files/shares', { form });
    return { url: publicUrl(api.baseUrl, created.path), expiresAt: created.expiresAt };
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      throw new ApiError('O servidor ainda não tem links públicos. Atualize a API.', 404, error);
    }
    throw error;
  }
}
