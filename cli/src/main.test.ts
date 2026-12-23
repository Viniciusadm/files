import assert from 'node:assert/strict';
import { execFile, spawn } from 'node:child_process';
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises';
import { createServer, type IncomingMessage, type Server } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, beforeEach, describe, it } from 'node:test';
import { fileURLToPath } from 'node:url';
import { RelayKey } from '@relay/core';

const MAIN = fileURLToPath(new URL('./main.ts', import.meta.url));
const key = RelayKey.generate();

interface StoredAttachment {
  id: number;
  messageId: number;
  fileName: string;
  mimeType: string;
  size: number;
  fileKind: string;
  extension: string;
  createdAt: string;
  bytes: Buffer;
}

interface StoredMessage {
  id: number;
  folderId: number;
  type: string;
  content: string | null;
  attachments: StoredAttachment[];
  createdAt: string;
  deletedAt: string | null;
}

let server: Server;
let baseUrl = '';
let work = '';
let nextId = 1;
let clock = 0;
let channels: Array<{ id: number; name: string; parentId: string | null; isSecure: boolean; icon: string; color: string }> = [];
let messages: StoredMessage[] = [];
let uploads = new Map<string, { meta: Record<string, unknown>; chunks: Buffer[] }>();
let shares: Array<{ name: string; mimeType: string; bytes: Buffer }> = [];
let log: string[] = [];
let syncs: Array<string | null> = [];

function send(response: import('node:http').ServerResponse, status: number, body: unknown) {
  response.writeHead(status, { 'Content-Type': 'application/json' });
  response.end(JSON.stringify({ success: status < 400, body, message: status < 400 ? 'ok' : String(body) }));
}

async function readBody(request: IncomingMessage): Promise<Buffer> {
  const chunks: Buffer[] = [];
  for await (const chunk of request) chunks.push(chunk as Buffer);
  return Buffer.concat(chunks);
}

async function formOf(request: IncomingMessage, body: Buffer): Promise<FormData> {
  return new Response(new Uint8Array(body), { headers: { 'Content-Type': String(request.headers['content-type']) } }).formData();
}

function remoteMessage(message: StoredMessage) {
  return {
    id: message.id, folderId: message.folderId, type: message.type, content: message.content, isFavorite: false,
    createdAt: message.createdAt, updatedAt: null, deletedAt: message.deletedAt, listItems: [],
    attachments: message.attachments.map(({ bytes, ...attachment }) => ({ ...attachment, url: null })),
  };
}

function timestamp(): string {
  clock++;
  return new Date(Date.UTC(2026, 0, 1, 0, clock)).toISOString();
}

before(async () => {
  server = createServer(async (request, response) => {
    const url = new URL(request.url ?? '/', 'http://localhost');
    const path = url.pathname.replace(/^\/api\//, '');
    const method = request.method ?? 'GET';
    const body = await readBody(request);
    log.push(`${method} ${path}`);
    if (request.headers['x-api-token'] !== 'manage_e2e') return send(response, 401, 'Unauthenticated.');
    const json = () => JSON.parse(body.toString('utf8') || '{}');
    let match: RegExpMatchArray | null;
    if (method === 'GET' && path === 'channels') return send(response, 200, channels);
    if (method === 'POST' && path === 'folders') {
      const data = json();
      const folder = { id: nextId++, name: data.name, parentId: data.parentId, isSecure: data.isSecure, icon: data.icon, color: data.color };
      channels.push(folder);
      return send(response, 201, { ...folder, updatedAt: null, lastMessage: null });
    }
    if (method === 'GET' && path === 'messages/sync') {
      const since = url.searchParams.get('since');
      syncs.push(since);
      const changed = messages.filter((message) => !since || message.id > Number(since));
      return send(response, 200, { messages: changed.map(remoteMessage), nextCursor: null, syncedAt: String(nextId - 1) });
    }
    if (method === 'POST' && path === 'uploads') {
      const meta = json();
      const id = `u${nextId++}`;
      uploads.set(id, { meta, chunks: [] });
      return send(response, 201, { uploadId: id, chunkSize: meta.chunkSize, totalChunks: Math.ceil(meta.size / meta.chunkSize), nextChunkIndex: 0, receivedBytes: 0, size: meta.size, status: 'pending' });
    }
    if (method === 'POST' && (match = path.match(/^uploads\/(\w+)\/chunks$/))) {
      const form = await formOf(request, body);
      const upload = uploads.get(match[1]!)!;
      upload.chunks[Number(form.get('chunkIndex'))] = Buffer.from(await (form.get('chunk') as Blob).arrayBuffer());
      return send(response, 200, {});
    }
    if (method === 'POST' && (match = path.match(/^uploads\/(\w+)\/complete$/))) return send(response, 200, {});
    if (method === 'POST' && path === 'messages') {
      const contentType = String(request.headers['content-type']);
      const message: StoredMessage = { id: nextId++, folderId: 0, type: 'text', content: null, attachments: [], createdAt: timestamp(), deletedAt: null };
      if (contentType.startsWith('application/json')) {
        const data = json();
        message.folderId = Number(data.folderId);
        message.content = data.content;
      } else {
        const form = await formOf(request, body);
        message.folderId = Number(form.get('folderId'));
        message.content = (form.get('content') as string | null) ?? null;
        message.type = 'file';
        for (let index = 0; form.has(`uploadIds[${index}]`); index++) {
          const upload = uploads.get(String(form.get(`uploadIds[${index}]`)))!;
          const field = (name: string) => String(form.get(`fileMetadata[${index}][${name}]`));
          message.attachments.push({
            id: nextId++, messageId: message.id, fileName: field('fileName'), mimeType: field('mimeType'), size: Number(field('size')),
            fileKind: field('fileKind'), extension: field('extension'), createdAt: timestamp(), bytes: Buffer.concat(upload.chunks),
          });
        }
      }
      messages.push(message);
      return send(response, 201, remoteMessage(message));
    }
    if (method === 'GET' && (match = path.match(/^attachments\/(\d+)\/download$/))) {
      const attachment = messages.flatMap((message) => message.attachments).find((item) => item.id === Number(match![1]));
      if (!attachment) return send(response, 404, 'não encontrado');
      response.writeHead(200, { 'Content-Length': String(attachment.bytes.length) });
      return response.end(attachment.bytes);
    }
    const remove = (ids: number[]) => {
      for (const message of messages) message.attachments = message.attachments.filter((attachment) => !ids.includes(attachment.id));
    };
    if (method === 'DELETE' && (match = path.match(/^attachments\/(\d+)$/))) {
      remove([Number(match[1])]);
      return send(response, 200, null);
    }
    if (method === 'POST' && path === 'attachments/bulk-delete') {
      remove(json().ids.map(Number));
      return send(response, 200, null);
    }
    if (method === 'DELETE' && (match = path.match(/^messages\/(\d+)$/))) {
      const found = messages.find((message) => message.id === Number(match![1]));
      if (found) found.deletedAt = timestamp();
      return send(response, 200, null);
    }
    if (method === 'POST' && path === 'files/shares') {
      const form = await formOf(request, body);
      shares.push({ name: String(form.get('name')), mimeType: String(form.get('mimeType')), bytes: Buffer.from(await (form.get('file') as Blob).arrayBuffer()) });
      return send(response, 201, { path: `/s/${shares.length}`, expiresAt: timestamp() });
    }
    return send(response, 404, 'rota inesperada');
  });
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const address = server.address() as import('node:net').AddressInfo;
  baseUrl = `http://127.0.0.1:${address.port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
  if (work) await rm(work, { recursive: true, force: true });
});

beforeEach(async () => {
  if (work) await rm(work, { recursive: true, force: true });
  work = await mkdtemp(join(tmpdir(), 'relay-e2e-'));
  nextId = 1;
  clock = 0;
  channels = [];
  messages = [];
  uploads = new Map();
  shares = [];
  log = [];
  syncs = [];
});

function relay(args: string[], options: { env?: Record<string, string | undefined>; input?: string } = {}): Promise<{ code: number; stdout: string; stderr: string }> {
  const env: Record<string, string | undefined> = {
    ...process.env,
    RELAY_CONFIG_DIR: join(work, 'config'),
    RELAY_SERVER: baseUrl,
    RELAY_TOKEN: 'manage_e2e',
    RELAY_KEY: key.encoded,
    RELAY_PIN: undefined,
    RELAY_FOLDER: undefined,
    ...options.env,
  };
  for (const name of Object.keys(env)) if (env[name] === undefined) delete env[name];
  return new Promise((resolve) => {
    const child = execFile(process.execPath, ['--experimental-transform-types', '--no-warnings', MAIN, ...args], { env: env as NodeJS.ProcessEnv, cwd: work }, (error, stdout, stderr) => {
      resolve({ code: error ? Number((error as { code?: number }).code ?? 1) : 0, stdout, stderr });
    });
    child.stdin?.end(options.input ?? '');
  });
}

describe('relay CLI', () => {
  it('saves a key and shows its fingerprint', async () => {
    const env = { RELAY_KEY: undefined, RELAY_SERVER: undefined, RELAY_TOKEN: undefined };
    const missing = await relay(['key', 'show'], { env });
    assert.equal(missing.code, 1);
    assert.match(missing.stderr, /Nenhuma chave configurada/);
    const invalid = await relay(['key', 'set', 'abc'], { env });
    assert.equal(invalid.code, 1);
    assert.match(invalid.stderr, /✗/);
    const set = await relay(['key', 'set', key.encoded], { env });
    assert.equal(set.code, 0, set.stderr);
    const shown = await relay(['key', 'show'], { env });
    assert.equal(shown.stdout.trim(), await key.fingerprint());
    const stored = JSON.parse(await readFile(join(work, 'config', 'config.json'), 'utf8'));
    assert.equal(stored.key, key.encoded);
  });

  it('stores preferences with config and reports status offline', async () => {
    const env = { RELAY_SERVER: undefined, RELAY_TOKEN: undefined, RELAY_KEY: undefined };
    const config = await relay(['config', '--server', 'relay.exemplo.com', '--default-folder', 'Caixa'], { env });
    assert.equal(config.code, 0, config.stderr);
    assert.match(config.stderr, /Servidor: https:\/\/relay\.exemplo\.com\/api\//);
    assert.match(config.stderr, /Pasta padrão: Caixa/);
    const status = await relay(['status'], { env });
    assert.equal(status.code, 0, status.stderr);
    assert.match(status.stderr, /Token: +\(não configurado\)/);
    assert.match(status.stderr, /Chave: +\(não configurada\)/);
  });

  it('asks to log in before talking to the server', async () => {
    const result = await relay(['ls'], { env: { RELAY_TOKEN: undefined } });
    assert.equal(result.code, 1);
    assert.match(result.stderr, /relay login/);
    assert.deepEqual(log, []);
  });

  it('explains a revoked token', async () => {
    const result = await relay(['folders'], { env: { RELAY_TOKEN: 'manage_revogado' } });
    assert.equal(result.code, 1);
    assert.match(result.stderr, /token revogado/);
  });

  it('sends, lists, downloads, pulls and removes files', async () => {
    await writeFile(join(work, 'relatório.txt'), 'conteúdo secreto');
    await writeFile(join(work, 'dados.bin'), Buffer.alloc(3 * 1024 * 1024 + 5, 7));

    const sent = await relay(['send', 'relatório.txt', 'dados.bin', '-m', 'legenda', '--json']);
    assert.equal(sent.code, 0, sent.stderr);
    const sentJson = JSON.parse(sent.stdout) as Array<{ name: string; size: number; folder: string }>;
    assert.deepEqual(sentJson.map((file) => [file.name, file.size, file.folder]), [['relatório.txt', 17, 'Transferências'], ['dados.bin', 3 * 1024 * 1024 + 5, 'Transferências']]);
    assert.equal(channels.length, 1);
    assert.equal(await key.decryptText(channels[0]!.name), 'Transferências');
    const stored = messages.flatMap((message) => message.attachments);
    assert.ok(!stored[0]!.bytes.includes(Buffer.from('secreto')));
    assert.equal(await key.decryptText(messages[0]!.content!), 'legenda');

    const listed = await relay(['ls', '--json']);
    assert.deepEqual(JSON.parse(listed.stdout).map((file: { name: string }) => file.name), ['dados.bin', 'relatório.txt']);
    const table = await relay(['ls']);
    assert.match(table.stdout, /relatório\.txt +17 B/);
    const folders = await relay(['folders', '--json']);
    assert.deepEqual(JSON.parse(folders.stdout), [{ id: '1', name: 'Transferências', path: 'Transferências', parentId: null, isSecure: false, files: 2 }]);

    const got = await relay(['get', 'relatorio.TXT', '-o', 'saida', '--json']);
    assert.equal(got.code, 0, got.stderr);
    assert.equal(await readFile(join(work, 'saida', 'relatório.txt'), 'utf8'), 'conteúdo secreto');
    const again = await relay(['get', '--latest', '-o', 'saida']);
    assert.equal(again.code, 0, again.stderr);
    assert.deepEqual((await readdir(join(work, 'saida'))).sort(), ['dados.bin', 'relatório.txt']);

    const pulled = await relay(['pull', '-o', 'pull', '--json']);
    assert.equal(pulled.code, 0, pulled.stderr);
    assert.deepEqual(pulled.stdout.trim().split('\n').map((line) => JSON.parse(line).name), ['relatório.txt', 'dados.bin']);
    const data = await readFile(join(work, 'pull', 'dados.bin'));
    assert.equal(data.length, 3 * 1024 * 1024 + 5);
    assert.ok(data.every((byte) => byte === 7));
    const nothing = await relay(['pull', '-o', 'pull']);
    assert.match(nothing.stderr, /Nada novo/);

    const removed = await relay(['rm', 'dados.bin']);
    assert.equal(removed.code, 0, removed.stderr);
    assert.ok(log.includes(`DELETE attachments/${stored[1]!.id}`));
    const missing = await relay(['get', 'dados.bin']);
    assert.equal(missing.code, 1);
    assert.match(missing.stderr, /não encontrado/);
  });

  it('sends notes from stdin and creates subfolders', async () => {
    const note = await relay(['note', '-'], { input: 'linha 1\nlinha 2\n' });
    assert.equal(note.code, 0, note.stderr);
    assert.equal(await key.decryptText(messages[0]!.content!), 'linha 1\nlinha 2');
    const empty = await relay(['note'], { input: '   ' });
    assert.equal(empty.code, 1);
    assert.match(empty.stderr, /Texto vazio/);

    const made = await relay(['mkdir', 'Projetos/Sub', '-p', 'Transferências']);
    assert.equal(made.code, 0, made.stderr);
    assert.equal(channels.at(-1)!.parentId, '1');
    const paths = JSON.parse((await relay(['folders', '--json'])).stdout).map((folder: { path: string }) => folder.path);
    assert.deepEqual(paths, ['Transferências', 'Transferências/Projetos/Sub']);
  });

  it('watches with incremental syncs and downloads what arrives later', async () => {
    await writeFile(join(work, 'a.txt'), 'primeiro');
    await writeFile(join(work, 'b.txt'), 'segundo');
    assert.equal((await relay(['mkdir', 'Para o PC'])).code, 0);
    assert.equal((await relay(['send', 'a.txt', '-t', 'Para o PC'])).code, 0);
    syncs = [];
    const child = spawn(process.execPath, ['--experimental-transform-types', '--no-warnings', MAIN, 'pull', 'Para o PC', '-o', 'chegou', '--watch', '1'], {
      cwd: work,
      stdio: 'ignore',
      env: { ...process.env, RELAY_CONFIG_DIR: join(work, 'config'), RELAY_SERVER: baseUrl, RELAY_TOKEN: 'manage_e2e', RELAY_KEY: key.encoded },
    });
    const until = async (condition: () => boolean | Promise<boolean>) => {
      const limit = Date.now() + 15_000;
      while (!(await condition())) {
        if (Date.now() > limit) throw new Error('tempo esgotado');
        await new Promise((resolve) => setTimeout(resolve, 50));
      }
    };
    const arrived = (name: string) => readFile(join(work, 'chegou', name), 'utf8').catch(() => null);
    try {
      await until(async () => (await arrived('a.txt')) === 'primeiro');
      await until(() => syncs.length >= 3);
      assert.equal(syncs.filter((since) => since === null).length, 1);
      assert.equal((await relay(['send', 'b.txt', '-t', 'Para o PC'])).code, 0);
      await until(async () => (await arrived('b.txt')) === 'segundo');
    } finally {
      const closed = new Promise((resolve) => child.once('close', resolve));
      child.kill();
      await closed;
    }
    assert.deepEqual((await readdir(join(work, 'chegou'))).sort(), ['a.txt', 'b.txt']);
  });

  it('recreates folders and only sends what is missing', async () => {
    await mkdir(join(work, 'Kpop', 'Twice', 'Momo'), { recursive: true });
    await mkdir(join(work, 'Kpop', 'Blackpink', 'Rosé'), { recursive: true });
    await writeFile(join(work, 'Kpop', 'Twice', 'grupo.jpg'), 'grupo');
    await writeFile(join(work, 'Kpop', 'Twice', 'Momo', 'a.jpg'), 'momo');
    await writeFile(join(work, 'Kpop', 'Blackpink', 'Rosé', 'a.jpg'), 'rosé');
    await writeFile(join(work, 'Kpop', '.oculto'), 'x');

    const first = await relay(['send', '-k', 'Kpop', '--json']);
    assert.equal(first.code, 0, first.stderr);
    assert.deepEqual(JSON.parse(first.stdout), { sent: 3, skipped: 0, failed: [] });
    const folders = JSON.parse((await relay(['folders', '--json'])).stdout) as Array<{ path: string; files: number }>;
    assert.deepEqual(
      folders.map((folder) => [folder.path, folder.files]).sort(),
      [['Kpop', 0], ['Kpop/Blackpink', 0], ['Kpop/Blackpink/Rosé', 1], ['Kpop/Twice', 1], ['Kpop/Twice/Momo', 1]],
    );

    await writeFile(join(work, 'Kpop', 'Twice', 'Momo', 'b.jpg'), 'nova');
    const second = await relay(['send', '-k', 'Kpop', '--json']);
    assert.deepEqual(JSON.parse(second.stdout), { sent: 1, skipped: 3, failed: [] });
    assert.equal(channels.length, 5);

    const loose = await relay(['send', '-k', 'Kpop/Twice/grupo.jpg']);
    assert.equal(loose.code, 1);
    assert.match(loose.stderr, /não é uma pasta/);
  });

  it('shows the text sent with the latest item or a given file', async () => {
    await writeFile(join(work, 'gravação.m4a'), 'áudio');
    await writeFile(join(work, 'foto.jpg'), 'foto');
    assert.equal((await relay(['send', 'gravação.m4a', '-m', 'Primeiro ponto.\n\nSegundo ponto.'])).code, 0);

    const latest = await relay(['text']);
    assert.equal(latest.code, 0, latest.stderr);
    assert.equal(latest.stdout, 'Primeiro ponto.\n\nSegundo ponto.\n');

    assert.equal((await relay(['send', 'foto.jpg'])).code, 0);
    const empty = await relay(['texto']);
    assert.equal(empty.code, 1);
    assert.match(empty.stderr, /"foto\.jpg" não tem texto/);

    const byFile = await relay(['text', '--file', 'gravacao.m4a', '--json']);
    assert.equal(byFile.code, 0, byFile.stderr);
    const json = JSON.parse(byFile.stdout);
    assert.equal(json.text, 'Primeiro ponto.\n\nSegundo ponto.');
    assert.deepEqual(json.files.map((file: { name: string }) => file.name), ['gravação.m4a']);
  });

  it('refuses folders without -r', async () => {
    const result = await relay(['send', '.']);
    assert.equal(result.code, 1);
    assert.match(result.stderr, /Use -r/);
  });

  it('lists notes and files as messages and deletes a whole message', async () => {
    await writeFile(join(work, 'a.txt'), 'conteúdo');
    assert.equal((await relay(['note', 'primeira nota'])).code, 0);
    assert.equal((await relay(['send', 'a.txt', '-m', 'legenda'])).code, 0);

    const listed = await relay(['messages', '--json']);
    assert.equal(listed.code, 0, listed.stderr);
    const items = JSON.parse(listed.stdout);
    assert.deepEqual(items.map((item: { text: string }) => item.text), ['legenda', 'primeira nota']);
    assert.equal(items[0].files[0].name, 'a.txt');
    assert.equal(items[0].folder, 'Transferências');

    const removed = await relay(['rm', '--message', String(items[1].id), '--json']);
    assert.equal(removed.code, 0, removed.stderr);
    assert.deepEqual(JSON.parse(removed.stdout).messages, [String(items[1].id)]);
    const after = JSON.parse((await relay(['historico', '--json'])).stdout);
    assert.equal(after.length, 1);
  });

  it('emits machine readable progress and errors with --json', async () => {
    await writeFile(join(work, 'b.bin'), Buffer.alloc(5000, 1));
    const sent = await relay(['send', 'b.bin', '--json']);
    assert.equal(sent.code, 0, sent.stderr);
    const events = sent.stderr.trim().split('\n').map((line) => JSON.parse(line));
    assert.ok(events.some((item) => item.event === 'progress' && item.name === 'b.bin' && item.total === 5028));
    assert.equal(events.at(-1).event, 'done');

    const fileId = JSON.parse(sent.stdout)[0].id;
    const fetched = await relay(['get', `#${fileId}`, '-o', 'saida', '--json']);
    assert.equal(fetched.code, 0, fetched.stderr);
    const done = fetched.stderr.trim().split('\n').map((line) => JSON.parse(line)).find((item) => item.event === 'done');
    assert.equal(done.path, join(work, 'saida', 'b.bin'));

    const failed = await relay(['get', 'nada', '--json']);
    assert.equal(failed.code, 1);
    assert.deepEqual(JSON.parse(failed.stderr.split('\n')[0]!), { event: 'error', message: 'Arquivo "nada" não encontrado.' });
  });

  it('reports status as JSON', async () => {
    const result = await relay(['status', '--json']);
    assert.equal(result.code, 0, result.stderr);
    const status = JSON.parse(result.stdout);
    assert.equal(status.loggedIn, true);
    assert.equal(status.key, await key.fingerprint());
    assert.deepEqual(status.connection, { ok: true, folders: 0 });

    const offline = JSON.parse((await relay(['status', '--json'], { env: { RELAY_TOKEN: undefined } })).stdout);
    assert.equal(offline.loggedIn, false);
    assert.equal(offline.connection, null);
  });

  it('shares local files through public links without needing the key', async () => {
    const env = { RELAY_KEY: undefined };
    await writeFile(join(work, 'tmp.png'), Buffer.from('imagem'));
    await writeFile(join(work, 'nota.txt'), 'texto');
    const named = await relay(['share', '--no-copy', '--json', '--name', 'Captura de tela.png', '--', 'tmp.png'], { env });
    assert.equal(named.code, 0, named.stderr);
    assert.deepEqual(JSON.parse(named.stdout), { urls: [`${baseUrl}/s/1`] });
    assert.deepEqual(shares, [{ name: 'Captura de tela.png', mimeType: 'image/png', bytes: Buffer.from('imagem') }]);
    assert.deepEqual(log, ['POST files/shares']);

    const many = await relay(['share', '--no-copy', 'tmp.png', 'nota.txt'], { env });
    assert.equal(many.code, 0, many.stderr);
    assert.equal(many.stdout, `${baseUrl}/s/2\n${baseUrl}/s/3\n`);
    assert.deepEqual(shares.slice(1).map((share) => share.name), ['tmp.png', 'nota.txt']);

    const ambiguous = await relay(['share', '--no-copy', '--name', 'x', 'tmp.png', 'nota.txt'], { env });
    assert.equal(ambiguous.code, 1);
    assert.match(ambiguous.stderr, /--name/);
    const missing = await relay(['share', '--no-copy', 'nada.png'], { env });
    assert.equal(missing.code, 1);
    assert.match(missing.stderr, /nada\.png/);
    assert.equal(shares.length, 3);
  });

  it('reads the key from stdin', async () => {
    const env = { RELAY_KEY: undefined };
    const result = await relay(['key', 'set', '-', '--json'], { env, input: `${key.encoded}\n` });
    assert.equal(result.code, 0, result.stderr);
    assert.deepEqual(JSON.parse(result.stdout), { fingerprint: await key.fingerprint() });
  });
});
