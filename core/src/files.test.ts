import { randomBytes } from 'node:crypto';
import { describe, expect, it, vi } from 'vitest';
import { ApiClient } from './api.ts';
import { bytesToBase64, concatBytes, utf8 } from './base64.ts';
import { MAX_FILE_BYTES, RelayService, UPLOAD_CHUNK_SIZE, type Folder, type RemoteMessage, type UploadSource } from './files.ts';
import { GCM_OVERHEAD } from './gcmStream.ts';
import { KeyError, RelayKey } from './key.ts';

type Handler = (request: { method: string; path: string; query: URLSearchParams; json: any; form: FormData | null }) => Response | Promise<Response>;

interface Recorded {
  method: string;
  path: string;
  json: any;
  form: FormData | null;
}

function ok(body: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: true, body }), { status });
}

function fail(status: number, message = 'erro'): Response {
  return new Response(JSON.stringify({ success: false, message }), { status });
}

function server(handler: Handler) {
  const calls: Recorded[] = [];
  const fetchImpl: typeof fetch = async (input, init) => {
    const url = new URL(String(input));
    const path = url.pathname.replace(/^\/api\//, '');
    const method = init?.method ?? 'GET';
    const form = init?.body instanceof FormData ? init.body : null;
    const json = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ method, path, json, form });
    return handler({ method, path, query: url.searchParams, json, form });
  };
  return { api: new ApiClient({ baseUrl: 'https://relay.test', fetch: fetchImpl, maxRetries: 0 }), calls };
}

function folder(overrides: Partial<Folder> = {}): Folder {
  return { id: '1', name: 'Docs', parentId: null, icon: 'Folder', color: '#000', isSecure: false, updatedAt: null, ...overrides };
}

function memorySource(name: string, bytes: Uint8Array, type?: string): UploadSource & { reads: Array<[number, number]> } {
  const reads: Array<[number, number]> = [];
  return {
    name,
    size: bytes.length,
    type,
    reads,
    async read(offset, length) {
      reads.push([offset, length]);
      return bytes.slice(offset, offset + length);
    },
  };
}

async function secureSetup(key: RelayKey, pin: string, secure: RelayKey) {
  const salt = randomBytes(16);
  const material = await crypto.subtle.importKey('raw', utf8(`${key.encoded}:${pin}`), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: 1000 }, material, 256);
  const envelope = await RelayKey.fromRaw(new Uint8Array(bits)).encryptBytes(secure.raw);
  return { configured: true, keySalt: salt.toString('base64'), keyIterations: 1000, keyEnvelope: envelope };
}

describe('RelayService folders', () => {
  it('decrypts folder names and applies defaults', async () => {
    const key = RelayKey.generate();
    const encrypted = await key.encryptText('Fotos');
    const secureName = await RelayKey.generate().encryptText('Segredo');
    const { api } = server(() => ok([
      { id: 5, name: encrypted, parentId: 2, icon: null, color: null, isSecure: 0, lastMessage: null, updatedAt: '2026-01-01' },
      { id: 6, name: 'Texto puro', parentId: null, icon: 'Star', color: '#fff', isSecure: false, lastMessage: null, updatedAt: null },
      { id: 7, name: secureName, parentId: null, icon: null, color: null, isSecure: '1', lastMessage: null, updatedAt: null },
    ]));
    const folders = await new RelayService(api, key).folders();
    expect(folders).toEqual([
      { id: '5', name: 'Fotos', parentId: '2', icon: 'Folder', color: '#3390ec', isSecure: false, updatedAt: '2026-01-01' },
      { id: '6', name: 'Texto puro', parentId: null, icon: 'Star', color: '#fff', isSecure: false, updatedAt: null },
      { id: '7', name: null, parentId: null, icon: 'Folder', color: '#3390ec', isSecure: true, updatedAt: null },
    ]);
  });

  it('creates folders with an encrypted, trimmed name', async () => {
    const key = RelayKey.generate();
    const { api, calls } = server(({ json }) => ok({ id: 9, ...json, updatedAt: null }));
    const created = await new RelayService(api, key).createFolder('  Nova  ', { parentId: '3', icon: 'Inbox' });
    expect(created).toMatchObject({ id: '9', name: 'Nova', parentId: '3', icon: 'Inbox', color: '#3390ec', isSecure: false });
    expect(calls[0]!.path).toBe('folders');
    expect(await key.decryptText(calls[0]!.json.name)).toBe('Nova');
  });

  it('refuses to create secure folders while locked', async () => {
    const { api, calls } = server(() => ok(null));
    await expect(new RelayService(api, RelayKey.generate()).createFolder('x', { isSecure: true })).rejects.toThrow(KeyError);
    expect(calls).toHaveLength(0);
  });

  it('renames and deletes folders', async () => {
    const key = RelayKey.generate();
    const { api, calls } = server(() => ok(null));
    const service = new RelayService(api, key);
    await service.renameFolder(folder({ id: '4' }), ' Outro ');
    await service.deleteFolder('4');
    expect(calls.map((call) => `${call.method} ${call.path}`)).toEqual(['PATCH folders/4', 'DELETE folders/4']);
    expect(await key.decryptText(calls[0]!.json.name)).toBe('Outro');
  });
});

describe('RelayService secure folders', () => {
  it('unlocks with the right PIN and uses version 2 envelopes', async () => {
    const key = RelayKey.generate();
    const secure = RelayKey.generate();
    const meta = await secureSetup(key, '1234', secure);
    const { api, calls } = server(({ path, json }) => (path.startsWith('user/secure-folders/') ? ok(meta) : ok({ id: 1, ...json })));
    const service = new RelayService(api, key);
    expect(await service.secureConfigured()).toBe(true);
    expect(service.secureUnlocked).toBe(false);
    expect(service.keyFor(true)).toBeNull();
    await service.unlockSecure('1234');
    expect(service.secureUnlocked).toBe(true);
    expect(service.keyFor(true)!.encoded).toBe(secure.encoded);
    expect(service.keyFor(false)).toBe(key);
    const created = await service.createFolder('Cofre', { isSecure: true });
    expect(created.name).toBe('Cofre');
    const sent = JSON.parse(calls.at(-1)!.json.name);
    expect(sent.version).toBe(2);
    expect(await secure.decryptText(calls.at(-1)!.json.name)).toBe('Cofre');
    service.lockSecure();
    expect(service.secureUnlocked).toBe(false);
  });

  it('rejects a wrong PIN', async () => {
    const key = RelayKey.generate();
    const meta = await secureSetup(key, '1234', RelayKey.generate());
    const { api } = server(() => ok(meta));
    const service = new RelayService(api, key);
    await expect(service.unlockSecure('4321')).rejects.toThrow('PIN incorreto.');
    expect(service.secureUnlocked).toBe(false);
  });

  it('reports the attempts left and the lock coming from the server', async () => {
    const key = RelayKey.generate();
    const meta = await secureSetup(key, '1234', RelayKey.generate());
    let attemptsLeft = 2;
    const { api, calls } = server(({ path }) => {
      if (path.endsWith('/meta')) return ok({ ...meta, attemptsLeft });
      attemptsLeft -= 1;
      return attemptsLeft > 0 ? fail(422, 'PIN inválido.') : fail(423, 'Muitas tentativas erradas. Tente de novo em 15 min.');
    });
    const service = new RelayService(api, key);
    await expect(service.unlockSecure('0000')).rejects.toThrow('PIN incorreto. Resta 1 tentativa.');
    await expect(service.unlockSecure('0000')).rejects.toThrow('Tente de novo em 15 min.');
    expect(calls.filter((call) => call.path.endsWith('/verify')).map((call) => call.json.pin)).toEqual(['0000', '0000']);
    expect(service.secureUnlocked).toBe(false);
  });

  it('validates the PIN format before calling the server', async () => {
    const { api, calls } = server(() => ok(null));
    const service = new RelayService(api, RelayKey.generate());
    for (const pin of ['123', '12345', 'abcd', '12 4', '']) {
      await expect(service.unlockSecure(pin)).rejects.toThrow('Informe o PIN de 4 dígitos.');
    }
    expect(calls).toHaveLength(0);
  });

  it('explains when secure folders are not configured', async () => {
    const { api } = server(() => ok({ configured: false, keySalt: null, keyIterations: null, keyEnvelope: null }));
    await expect(new RelayService(api, RelayKey.generate()).unlockSecure('1234')).rejects.toThrow('ainda não foram configuradas');
  });
});

describe('RelayService messages', () => {
  it('pages through sync until the cursor ends', async () => {
    const pages: Record<string, { messages: Array<Partial<RemoteMessage>>; nextCursor: string | null; syncedAt: string }> = {
      '': { messages: [{ id: '1' }, { id: '2' }], nextCursor: 'c2', syncedAt: 'T1' },
      c2: { messages: [{ id: '3' }], nextCursor: null, syncedAt: 'T2' },
    };
    const { api, calls } = server(({ query }) => ok(pages[query.get('cursor') ?? '']));
    const onPage = vi.fn();
    const result = await new RelayService(api, RelayKey.generate()).sync('2026-01-01', onPage);
    expect(result.messages.map((message) => message.id)).toEqual(['1', '2', '3']);
    expect(result.syncedAt).toBe('T1');
    expect(onPage).toHaveBeenCalledTimes(2);
    expect(calls.map((call) => call.path)).toEqual(['messages/sync', 'messages/sync']);
  });

  it('maps remote messages into decrypted messages', async () => {
    const key = RelayKey.generate();
    const remote: RemoteMessage = {
      id: '10',
      folderId: '3',
      type: null,
      content: await key.encryptText('olá'),
      isFavorite: 1,
      createdAt: '2026-02-01',
      updatedAt: '2026-02-02',
      deletedAt: null,
      attachments: [
        { id: '100', messageId: '10', fileName: await key.encryptText('Foto.JPG'), mimeType: null, size: '1028', url: null, fileKind: 'other', extension: null, createdAt: null },
        { id: '101', messageId: '10', fileName: 'sem.zip', mimeType: 'application/zip', size: 5, url: '/api/x', fileKind: 'archive', extension: 'ZIP', createdAt: '2026-03-01' },
        { id: '102', messageId: '10', fileName: await RelayKey.generate().encryptText('x'), mimeType: null, size: null, url: null, fileKind: null, extension: null, createdAt: null },
      ],
      listItems: [
        { id: 'b', text: await key.encryptText('segundo'), isChecked: 0, position: 2 },
        { id: 'a', text: 'primeiro', isChecked: true, position: 1 },
        { id: 'c', text: null, isChecked: null, position: null },
      ],
    };
    const { api } = server(() => ok(null));
    const message = await new RelayService(api, key).decryptMessage(remote, false);
    expect(message).toMatchObject({ id: '10', folderId: '3', type: 'text', text: 'olá', isFavorite: true });
    expect(message.attachments[0]).toEqual({
      id: '100', messageId: '10', folderId: '3', name: 'Foto.JPG', mimeType: 'image/jpeg', size: 1000, kind: 'image',
      extension: 'jpg', url: '/api/attachments/100/download', createdAt: '2026-02-01', isFavorite: true,
    });
    expect(message.attachments[1]).toMatchObject({ size: 0, kind: 'archive', extension: 'zip', url: '/api/x', createdAt: '2026-03-01' });
    expect(message.attachments[2]).toMatchObject({ name: null, size: 0, kind: 'other', extension: '', mimeType: 'application/octet-stream' });
    expect(message.listItems).toEqual([
      { id: 'c', text: null, checked: false, position: 0 },
      { id: 'a', text: 'primeiro', checked: true, position: 1 },
      { id: 'b', text: 'segundo', checked: false, position: 2 },
    ]);
  });

  it('hides content of secure messages while locked', async () => {
    const secure = RelayKey.generate();
    const { api } = server(() => ok(null));
    const remote = { id: '1', folderId: '2', type: 'text', content: await secure.encryptText('x'), attachments: null, listItems: null, isFavorite: null, createdAt: null, updatedAt: null, deletedAt: null };
    const message = await new RelayService(api, RelayKey.generate()).decryptMessage(remote, true);
    expect(message.text).toBeNull();
    expect(message.isFavorite).toBe(false);
    expect(message.attachments).toEqual([]);
  });

  it('sends encrypted notes', async () => {
    const key = RelayKey.generate();
    const { api, calls } = server(({ json }) => ok({ id: 1, folderId: json.folderId, type: 'text', content: json.content, attachments: [], listItems: [], isFavorite: false, createdAt: null, updatedAt: null, deletedAt: null }));
    const message = await new RelayService(api, key).sendNote(folder({ id: '8' }), 'nota');
    expect(message.text).toBe('nota');
    expect(calls[0]!.json.folderId).toBe('8');
    expect(calls[0]!.json.content).not.toContain('nota');
  });

  it('builds the multipart body for messages with uploads', async () => {
    const key = RelayKey.generate();
    const { api, calls } = server(({ form }) => ok({ id: 1, folderId: form!.get('folderId'), type: 'file', content: form!.get('content'), attachments: [], listItems: [], isFavorite: 0, createdAt: null, updatedAt: null, deletedAt: null }));
    const service = new RelayService(api, key);
    const message = await service.createMessage(folder({ id: '4' }), [
      { uploadId: 'u1', metadata: { fileName: 'a', size: '10' } },
      { uploadId: 'u2', metadata: { fileName: 'b' } },
    ], 'legenda');
    const entries = [...calls[0]!.form!.entries()].filter(([name]) => name !== 'content');
    expect(entries).toEqual([
      ['folderId', '4'],
      ['uploadIds[0]', 'u1'],
      ['fileMetadata[0][fileName]', 'a'],
      ['fileMetadata[0][size]', '10'],
      ['uploadIds[1]', 'u2'],
      ['fileMetadata[1][fileName]', 'b'],
    ]);
    expect(message.text).toBe('legenda');
    await service.createMessage(folder(), [], '   ');
    expect(calls[1]!.form!.has('content')).toBe(false);
  });
});

describe('RelayService bulk actions', () => {
  it('deletes a single file directly and many in batches of 50', async () => {
    const { api, calls } = server(() => ok(null));
    const service = new RelayService(api, RelayKey.generate());
    await service.deleteFiles(['1']);
    const ids = Array.from({ length: 120 }, (_, index) => String(index));
    await service.deleteFiles(ids);
    expect(calls.map((call) => `${call.method} ${call.path}`)).toEqual([
      'DELETE attachments/1',
      'POST attachments/bulk-delete',
      'POST attachments/bulk-delete',
      'POST attachments/bulk-delete',
    ]);
    expect(calls.slice(1).map((call) => call.json.ids.length)).toEqual([50, 50, 20]);
    expect(calls.slice(1).flatMap((call) => call.json.ids)).toEqual(ids);
  });

  it('does nothing when deleting an empty list', async () => {
    const { api, calls } = server(() => ok(null));
    await new RelayService(api, RelayKey.generate()).deleteFiles([]);
    expect(calls).toHaveLength(0);
  });

  it('moves files in batches to the target folder', async () => {
    const { api, calls } = server(() => ok(null));
    await new RelayService(api, RelayKey.generate()).moveFiles(Array.from({ length: 51 }, (_, index) => String(index)), folder({ id: '9' }));
    expect(calls.map((call) => [call.json.ids.length, call.json.targetFolderId])).toEqual([[50, '9'], [1, '9']]);
  });

  it('hits the toggle and delete endpoints', async () => {
    const key = RelayKey.generate();
    const { api, calls } = server(() => ok(null));
    const service = new RelayService(api, key);
    await service.deleteMessage('1');
    await service.toggleFavorite('2');
    await service.toggleFileFavorite('3');
    await service.toggleListItem('4', '5');
    await service.renameFile({ id: '6' } as never, false, ' novo.txt ');
    expect(calls.map((call) => `${call.method} ${call.path}`)).toEqual([
      'DELETE messages/1',
      'PATCH messages/2/favorite',
      'PATCH attachments/3/favorite',
      'PATCH messages/4/list-items/5/toggle',
      'PATCH attachments/6/rename',
    ]);
    expect(await key.decryptText(calls[4]!.json.name)).toBe('novo.txt');
  });
});

function transferServer(chunkSize: number, options: { failChunk?: (index: number, attempt: number) => Response | null } = {}) {
  const chunks = new Map<number, Uint8Array>();
  const attempts = new Map<number, number>();
  let session: any = null;
  let completed = false;
  let deleted = false;
  const handle = server(async ({ method, path, json, form }) => {
    if (method === 'POST' && path === 'uploads') {
      session = { uploadId: 'u1', chunkSize, totalChunks: Math.ceil(json.size / chunkSize), nextChunkIndex: 0, receivedBytes: 0, size: json.size, status: 'pending', request: json };
      return ok(session, 201);
    }
    if (method === 'POST' && path === 'uploads/u1/chunks') {
      const index = Number(form!.get('chunkIndex'));
      const attempt = (attempts.get(index) ?? 0) + 1;
      attempts.set(index, attempt);
      const failure = options.failChunk?.(index, attempt);
      if (failure) return failure;
      chunks.set(index, new Uint8Array(await (form!.get('chunk') as Blob).arrayBuffer()));
      session.nextChunkIndex = index + 1;
      return ok(session);
    }
    if (method === 'GET' && path === 'uploads/u1') return ok(session);
    if (method === 'POST' && path === 'uploads/u1/complete') {
      completed = true;
      return ok(session);
    }
    if (method === 'DELETE' && path === 'uploads/u1') {
      deleted = true;
      return ok(null);
    }
    if (method === 'GET' && path === 'attachments/1/download') {
      const bytes = concatBytes([...chunks.keys()].sort((a, b) => a - b).map((index) => chunks.get(index)!));
      const stream = new ReadableStream<Uint8Array>({
        start(controller) {
          for (let offset = 0; offset < bytes.length; offset += 777) controller.enqueue(bytes.slice(offset, offset + 777));
          controller.close();
        },
      });
      return new Response(stream, { status: 200, headers: { 'Content-Length': String(bytes.length) } });
    }
    return fail(404, 'não encontrado');
  });
  return { ...handle, chunks, attempts, get session() { return session; }, get completed() { return completed; }, get deleted() { return deleted; } };
}

describe('RelayService transfers', () => {
  it('uploads in chunks and downloads back the same bytes', async () => {
    const key = RelayKey.generate();
    const plain = new Uint8Array(randomBytes(10_000));
    const fake = transferServer(4096);
    const service = new RelayService(fake.api, key);
    const progress: number[] = [];
    const uploaded = await service.upload(folder(), memorySource('Relatório.PDF', plain), { onProgress: ({ done }) => progress.push(done) });
    const encryptedSize = plain.length + GCM_OVERHEAD;
    expect(fake.completed).toBe(true);
    expect([...fake.chunks.values()].map((chunk) => chunk.length)).toEqual([4096, 4096, encryptedSize - 8192]);
    expect(progress).toEqual([0, 4096, 8192, encryptedSize]);
    expect(fake.session.request).toMatchObject({ mimeType: 'application/pdf', size: encryptedSize, chunkSize: UPLOAD_CHUNK_SIZE, extension: 'pdf', fileKind: 'pdf', compressed: false });
    expect(await key.decryptText(fake.session.request.fileName)).toBe('Relatório.PDF');
    expect(uploaded).toEqual({
      uploadId: 'u1',
      metadata: { fileName: fake.session.request.fileName, mimeType: 'application/pdf', fileKind: 'pdf', extension: 'pdf', compressed: 'false', size: String(encryptedSize) },
    });

    const received: Uint8Array[] = [];
    const downloadProgress: Array<[number, number]> = [];
    const file = { id: '1', url: '/api/attachments/1/download', size: plain.length } as never;
    await service.download(file, false, (data) => { received.push(data.slice()); }, { onProgress: ({ done, total }) => downloadProgress.push([done, total]) });
    expect(concatBytes(received)).toEqual(plain);
    expect(downloadProgress[0]).toEqual([0, encryptedSize]);
    expect(downloadProgress.at(-1)).toEqual([encryptedSize, encryptedSize]);
  });

  it('uploads empty files as a single tag chunk', async () => {
    const key = RelayKey.generate();
    const fake = transferServer(4096);
    await new RelayService(fake.api, key).upload(folder(), memorySource('vazio.txt', new Uint8Array(0)));
    expect([...fake.chunks.values()].map((chunk) => chunk.length)).toEqual([GCM_OVERHEAD]);
  });

  it('reads the source in 1 MiB slices', async () => {
    const fake = transferServer(UPLOAD_CHUNK_SIZE);
    const source = memorySource('grande.bin', new Uint8Array(2.5 * 1024 * 1024));
    await new RelayService(fake.api, RelayKey.generate()).upload(folder(), source);
    expect(source.reads).toEqual([[0, 1048576], [1048576, 1048576], [2097152, 524288]]);
  });

  it('rejects files above the limit before contacting the server', async () => {
    const fake = transferServer(4096);
    const source = { name: 'enorme.iso', size: MAX_FILE_BYTES + 1, read: async () => new Uint8Array(0) };
    await expect(new RelayService(fake.api, RelayKey.generate()).upload(folder(), source)).rejects.toThrow('passa do limite de 1 GB');
    expect(fake.calls).toHaveLength(0);
  });

  it('treats a 409 for an already received chunk as success', async () => {
    const fake = transferServer(4096, {
      failChunk: (index, attempt) => {
        if (index === 1 && attempt === 1) {
          fake.chunks.set(1, new Uint8Array(4096));
          fake.session.nextChunkIndex = 2;
          return fail(409, 'duplicado');
        }
        return null;
      },
    });
    await new RelayService(fake.api, RelayKey.generate()).upload(folder(), memorySource('a.bin', new Uint8Array(10_000)));
    expect(fake.attempts.get(1)).toBe(1);
    expect(fake.completed).toBe(true);
  });

  it('retries chunks after server errors', async () => {
    vi.useFakeTimers();
    try {
      const fake = transferServer(4096, { failChunk: (index, attempt) => (index === 0 && attempt < 3 ? fail(500) : null) });
      let settled = false;
      const pending = new RelayService(fake.api, RelayKey.generate()).upload(folder(), memorySource('a.bin', new Uint8Array(100))).finally(() => { settled = true; });
      while (!settled) await vi.advanceTimersByTimeAsync(500);
      await pending;
      expect(fake.attempts.get(0)).toBe(3);
      expect(fake.completed).toBe(true);
    } finally {
      vi.useRealTimers();
    }
  });

  it('aborts the upload session when a chunk fails for good', async () => {
    const fake = transferServer(4096, { failChunk: () => fail(422, 'chunk inválido') });
    await expect(new RelayService(fake.api, RelayKey.generate()).upload(folder(), memorySource('a.bin', new Uint8Array(100)))).rejects.toThrow('chunk inválido');
    await vi.waitFor(() => expect(fake.deleted).toBe(true));
    expect(fake.attempts.get(0)).toBe(1);
    expect(fake.completed).toBe(false);
  });

  it('stops when the signal is aborted', async () => {
    const fake = transferServer(4096);
    const controller = new AbortController();
    controller.abort(new Error('cancelado'));
    const upload = new RelayService(fake.api, RelayKey.generate()).upload(folder(), memorySource('a.bin', new Uint8Array(100)), { signal: controller.signal });
    await expect(upload).rejects.toThrow('cancelado');
  });

  it('needs the secure key to upload into secure folders', async () => {
    const fake = transferServer(4096);
    await expect(new RelayService(fake.api, RelayKey.generate()).upload(folder({ isSecure: true }), memorySource('a', new Uint8Array(1)))).rejects.toThrow(KeyError);
    expect(fake.calls).toHaveLength(0);
  });

  it('sendFile uploads and creates the message', async () => {
    const key = RelayKey.generate();
    const fake = transferServer(4096);
    const original = fake.api.request.bind(fake.api);
    let form: FormData | undefined;
    fake.api.request = (async (method: string, path: string, options: any) => {
      if (path === 'messages') {
        form = options.form;
        return { id: 1, folderId: '1', type: 'file', content: null, attachments: [], listItems: [], isFavorite: false, createdAt: null, updatedAt: null, deletedAt: null };
      }
      return original(method, path, options);
    }) as typeof fake.api.request;
    await new RelayService(fake.api, key).sendFile(folder(), memorySource('a.txt', utf8('oi')), { text: 'legenda' });
    expect(form!.get('uploadIds[0]')).toBe('u1');
    expect(form!.get('fileMetadata[0][mimeType]')).toBe('text/plain');
    expect(await key.decryptText(String(form!.get('content')))).toBe('legenda');
  });

  it('reports missing files and other download failures', async () => {
    const { api } = server(({ path }) => (path === 'attachments/404/download' ? fail(404) : fail(403)));
    const service = new RelayService(api, RelayKey.generate());
    await expect(service.download({ id: '404', url: '/api/attachments/404/download', size: 1 } as never, false, () => undefined)).rejects.toThrow('Arquivo não encontrado no servidor.');
    await expect(service.download({ id: '1', url: '/api/attachments/1/download', size: 1 } as never, false, () => undefined)).rejects.toMatchObject({ message: 'Falha no download (403).', status: 403 });
  });

  it('fails downloads with the wrong key', async () => {
    const key = RelayKey.generate();
    const fake = transferServer(4096);
    await new RelayService(fake.api, key).upload(folder(), memorySource('a', new Uint8Array(500)));
    const other = new RelayService(fake.api, RelayKey.generate());
    await expect(other.download({ id: '1', url: '/api/attachments/1/download', size: 500 } as never, false, () => undefined)).rejects.toThrow(KeyError);
  });
});

describe('RelayService misc', () => {
  it('uses a base64 key consistent with bytesToBase64', () => {
    const key = RelayKey.generate();
    expect(bytesToBase64(key.raw)).toBe(key.encoded);
  });
});
