import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, afterEach, before, beforeEach, describe, it } from 'node:test';
import { ApiError, RelayKey } from '@relay/core';
import { Context, describeError, normalize } from './context.ts';
import { CliError } from './output.ts';

const key = RelayKey.generate();
const realFetch = globalThis.fetch;
let directory = '';
let requests: Array<{ method: string; path: string; body: unknown }> = [];
let channels: unknown[] = [];
let messages: unknown[] = [];

function ok(body: unknown): Response {
  return new Response(JSON.stringify({ success: true, body }), { status: 200 });
}

before(async () => {
  directory = await mkdtemp(join(tmpdir(), 'relay-context-'));
});

after(async () => {
  await rm(directory, { recursive: true, force: true });
});

beforeEach(() => {
  process.env.RELAY_CONFIG_DIR = directory;
  process.env.RELAY_SERVER = 'https://relay.test';
  process.env.RELAY_TOKEN = 'manage_token';
  process.env.RELAY_KEY = key.encoded;
  delete process.env.RELAY_PIN;
  delete process.env.RELAY_FOLDER;
  requests = [];
  channels = [];
  messages = [];
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input));
    const path = url.pathname.replace(/^\/api\//, '');
    const method = init?.method ?? 'GET';
    const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    requests.push({ method, path, body });
    assert.equal((init?.headers as Record<string, string>)['X-API-Token'], 'manage_token');
    if (path === 'channels') return ok(channels);
    if (path === 'messages/sync') return ok({ messages, nextCursor: null, syncedAt: 'T' });
    if (method === 'POST' && path === 'folders') return ok({ id: 99, ...body, updatedAt: null });
    return new Response(JSON.stringify({ success: false, message: 'rota inesperada' }), { status: 404 });
  };
});

afterEach(() => {
  globalThis.fetch = realFetch;
});

async function channel(id: number, name: string | null, parentId: number | null = null, isSecure = false, nameKey: RelayKey = key) {
  return { id, name: name === null ? null : await nameKey.encryptText(name), parentId, icon: null, color: null, isSecure, lastMessage: null, updatedAt: null };
}

async function message(id: number, folderId: number, files: Array<[number, string, string | null]>, deletedAt: string | null = null) {
  return {
    id, folderId, type: 'file', content: null, isFavorite: false, createdAt: '2026-01-01', updatedAt: null, deletedAt, listItems: [],
    attachments: await Promise.all(files.map(async ([fileId, name, createdAt]) => ({ id: fileId, messageId: id, fileName: await key.encryptText(name), mimeType: null, size: 100, url: null, fileKind: null, extension: null, createdAt }))),
  };
}

describe('normalize', () => {
  it('removes accents, case, outer spaces and trailing slashes', () => {
    assert.equal(normalize('  Transferências/ '), 'transferencias');
    assert.equal(normalize('Pai/Filha//'), 'pai/filha');
    assert.equal(normalize('ÇÃO'), 'cao');
  });
});

describe('describeError', () => {
  it('explains expired sessions and passes other messages through', () => {
    assert.match(describeError(new ApiError('x', 401)), /relay login/);
    assert.equal(describeError(new ApiError('Limite atingido', 429)), 'Limite atingido');
    assert.equal(describeError(new CliError('falhou')), 'falhou');
    assert.equal(describeError('texto'), 'texto');
    assert.equal(describeError(42), '42');
  });
});

describe('Context.open', () => {
  it('requires login', async () => {
    delete process.env.RELAY_TOKEN;
    await assert.rejects(Context.open(), (error: unknown) => error instanceof CliError && /relay login/.test(error.message));
  });

  it('requires a key unless told otherwise', async () => {
    delete process.env.RELAY_KEY;
    await assert.rejects(Context.open(), /relay pair/);
    const context = await Context.open({ needsKey: false });
    assert.ok(context.service.key);
  });

  it('rejects an invalid key', async () => {
    process.env.RELAY_KEY = 'curta';
    await assert.rejects(Context.open(), /base64 válido/);
    process.env.RELAY_KEY = Buffer.alloc(16).toString('base64');
    await assert.rejects(Context.open(), /32 bytes/);
  });

  it('uses the configured default folder name', async () => {
    process.env.RELAY_FOLDER = 'Caixa';
    assert.equal((await Context.open()).defaultFolderName, 'Caixa');
  });
});

describe('Context library', () => {
  it('loads once, skips deleted messages and sorts files newest first', async () => {
    channels = [await channel(1, 'Docs')];
    messages = [
      await message(10, 1, [[100, 'velho.txt', '2026-01-01'], [101, 'empate-a.txt', '2026-02-01']]),
      await message(11, 1, [[102, 'empate-b.txt', '2026-02-01'], [103, 'novo.txt', '2026-03-01']]),
      await message(12, 1, [[104, 'apagado.txt', '2026-04-01']], '2026-04-02'),
    ];
    const context = await Context.open();
    const library = await context.load();
    await context.load();
    assert.deepEqual(library.files.map((file) => file.name), ['novo.txt', 'empate-b.txt', 'empate-a.txt', 'velho.txt']);
    assert.equal(library.messages.length, 2);
    assert.equal(requests.filter((request) => request.path === 'channels').length, 1);
    context.invalidate();
    await context.load();
    assert.equal(requests.filter((request) => request.path === 'channels').length, 2);
  });

  it('builds folder paths, marking unreadable folders and surviving cycles', async () => {
    channels = [await channel(1, 'Pai'), await channel(2, 'Filha', 1), await channel(3, null, 2), await channel(4, 'A', 5), await channel(5, 'B', 4)];
    const context = await Context.open();
    const { folders } = await context.load();
    const byId = (id: string) => folders.find((folder) => folder.id === id)!;
    assert.equal(context.folderPath(byId('2'), folders), 'Pai/Filha');
    assert.equal(context.folderPath(byId('3'), folders), 'Pai/Filha/🔒');
    assert.equal(context.folderPath(byId('4'), folders), 'B/A');
  });

  it('finds folders by id, path and name', async () => {
    channels = [await channel(1, 'Trabalho'), await channel(2, 'Notas', 1), await channel(3, 'Notas'), await channel(4, 'Fotos')];
    const context = await Context.open();
    assert.equal((await context.findFolder('#4'))?.id, '4');
    assert.equal((await context.findFolder('4'))?.id, '4');
    assert.equal((await context.findFolder('trabalho/notas/'))?.id, '2');
    assert.equal((await context.findFolder('Notas'))?.id, '3');
    assert.equal((await context.findFolder('fotos'))?.id, '4');
    assert.equal(await context.findFolder('Nada'), null);
  });

  it('reports ambiguous folder names', async () => {
    channels = [await channel(1, 'A'), await channel(2, 'Notas', 1), await channel(3, 'B'), await channel(4, 'Notas', 3)];
    const context = await Context.open();
    await assert.rejects(context.findFolder('notas'), /Há 2 pastas chamadas "notas"/);
  });

  it('requireFolder explains missing and locked folders', async () => {
    channels = [await channel(1, 'Cofre', null, true, RelayKey.generate())];
    const context = await Context.open();
    await assert.rejects(context.requireFolder('Outra'), /não encontrada/);
    await assert.rejects(context.requireFolder('#1'), /RELAY_PIN/);
    assert.equal(context.isSecure('1', (await context.load()).folders), true);
    assert.equal(context.isSecure('999', (await context.load()).folders), false);
  });

  it('creates the default folder when it does not exist', async () => {
    const context = await Context.open();
    const folder = await context.targetFolder(undefined);
    assert.equal(folder.id, '99');
    assert.equal(folder.name, 'Transferências');
    const created = requests.find((request) => request.method === 'POST' && request.path === 'folders')!;
    assert.equal((created.body as { icon: string }).icon, 'Inbox');
    assert.equal(await key.decryptText((created.body as { name: string }).name), 'Transferências');
  });

  it('reuses an existing default folder ignoring accents', async () => {
    channels = [await channel(7, 'transferencias')];
    const context = await Context.open();
    assert.equal((await context.targetFolder(undefined)).id, '7');
    assert.equal((await context.targetFolder('#7')).id, '7');
    assert.equal(requests.some((request) => request.path === 'folders'), false);
  });

  it('resolves files by id or name within an optional folder', async () => {
    channels = [await channel(1, 'A'), await channel(2, 'B')];
    messages = [await message(10, 1, [[100, 'Relatório.pdf', null], [101, 'foto.jpg', null]]), await message(11, 2, [[102, 'foto.jpg', null]])];
    const context = await Context.open();
    assert.deepEqual((await context.resolveFiles(['#100', 'relatorio.PDF', '101'])).map((file) => file.id), ['100', '100', '101']);
    assert.deepEqual((await context.resolveFiles(['foto.jpg'], 'B')).map((file) => file.id), ['102']);
    await assert.rejects(context.resolveFiles(['foto.jpg']), /Há 2 arquivos chamados "foto.jpg" \(#102, #101\)/);
    await assert.rejects(context.resolveFiles(['sumiu.txt']), /não encontrado/);
    await assert.rejects(context.resolveFiles(['#100'], 'B'), /não encontrado/);
  });
});

describe('latestMessage', () => {
  it('picks the newest item of the folder and skips notes when a file is needed', async () => {
    channels = [await channel(1, 'Para o PC'), await channel(2, 'Outra')];
    const note = { ...(await message(12, 1, [])), type: 'text', content: await key.encryptText('oi'), createdAt: '2026-01-03' };
    messages = [
      { ...(await message(10, 1, [[100, 'velho.txt', '2026-01-01']])), createdAt: '2026-01-01' },
      { ...(await message(11, 1, [[101, 'novo.txt', '2026-01-02']])), createdAt: '2026-01-02' },
      note,
      { ...(await message(13, 2, [[102, 'alheio.txt', '2026-01-04']])), createdAt: '2026-01-04' },
    ];
    const context = await Context.open();
    assert.equal((await context.latestMessage('Para o PC')).message.text, 'oi');
    assert.equal((await context.latestMessage('Para o PC', true)).message.attachments[0]!.name, 'novo.txt');
  });

  it('explains when the folder is empty', async () => {
    channels = [await channel(1, 'Para o PC')];
    const context = await Context.open();
    await assert.rejects(context.latestMessage('Para o PC'), CliError);
  });
});
