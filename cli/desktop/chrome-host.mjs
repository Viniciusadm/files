import { spawn } from 'node:child_process';
import { createWriteStream } from 'node:fs';
import { mkdir, mkdtemp, open, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';

const relay = process.env.RELAY_BIN;
const logPath = process.env.RELAY_LOG;

async function readMessage() {
  const chunks = [];
  for await (const chunk of process.stdin) {
    chunks.push(chunk);
    const buffer = Buffer.concat(chunks);
    if (buffer.length >= 4 && buffer.length >= 4 + buffer.readUInt32LE(0)) {
      return JSON.parse(buffer.subarray(4, 4 + buffer.readUInt32LE(0)).toString('utf8'));
    }
  }
  throw new Error('Mensagem incompleta do navegador.');
}

function reply(message) {
  const body = Buffer.from(JSON.stringify(message), 'utf8');
  const header = Buffer.alloc(4);
  header.writeUInt32LE(body.length, 0);
  return new Promise((resolve) => process.stdout.write(Buffer.concat([header, body]), resolve));
}

async function log(line) {
  await mkdir(dirname(logPath), { recursive: true });
  const handle = await open(logPath, 'a');
  await handle.write(`${new Date().toISOString()} ${line}\n`);
  return handle;
}

async function run(args, input, describe) {
  const handle = await log(`${describe}`);
  try {
    return await new Promise((resolve, reject) => {
      const child = spawn(relay, args, { stdio: [input === undefined ? 'ignore' : 'pipe', handle.fd, handle.fd] });
      child.once('error', reject);
      child.once('close', (code) => resolve(code === 0));
      if (input !== undefined) child.stdin.end(input);
    });
  } finally {
    await handle.close();
  }
}

function safeName(name) {
  const cleaned = String(name ?? '').replace(/[\/\\\0]/g, '_').replace(/^\.+/, '').trim().slice(0, 200);
  return cleaned || 'arquivo';
}

async function sendFile(name, write) {
  const directory = await mkdtemp(join(tmpdir(), 'relay-chrome-'));
  try {
    const path = join(directory, safeName(name));
    await write(path);
    return await run(['send', '--notify', path], undefined, `send ${name}`);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
}

async function download(url, path) {
  const response = await fetch(url, { headers: { 'user-agent': 'Mozilla/5.0' } });
  if (!response.ok || !response.body) throw new Error(`Download falhou (${response.status}): ${url}`);
  await pipeline(Readable.fromWeb(response.body), createWriteStream(path));
}

function notify(title, body) {
  return new Promise((resolve) => {
    const child = spawn('notify-send', ['--app-name=Relay', '--icon=dialog-error', '--', title, body], { stdio: 'ignore' });
    child.once('error', resolve);
    child.once('close', resolve);
  });
}

async function handle(message) {
  switch (message?.type) {
    case 'note':
      return run(['note', '--notify', '-'], String(message.text ?? ''), 'note');
    case 'file':
      return sendFile(message.name, (path) => writeFile(path, Buffer.from(message.data, 'base64')));
    case 'url':
      return sendFile(message.name, (path) => download(message.url, path));
    default:
      throw new Error('Pedido desconhecido do navegador.');
  }
}

try {
  const ok = await handle(await readMessage());
  await reply({ ok });
} catch (error) {
  const reason = error instanceof Error ? error.message : String(error);
  await log(`erro: ${reason}`).then((handle) => handle.close()).catch(() => {});
  await notify('Falha ao enviar para o celular', reason);
  await reply({ ok: false, error: reason });
}
process.exit(0);
