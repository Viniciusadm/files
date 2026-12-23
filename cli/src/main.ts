import {
  ApiClient,
  RelayKey,
  PairingRequest,
  createApiToken,
  formatBytes,
  guessMimeType,
  login,
  logout,
  normalizeBaseUrl,
  type FileItem,
  type Message,
} from '@relay/core';
import { Command, Option } from 'commander';
import { mkdir, mkdtemp, rm } from 'node:fs/promises';
import { homedir, hostname, tmpdir } from 'node:os';
import { basename, join, resolve } from 'node:path';
import { copyFiles, copyImage, copyText, isClipboardImage } from './clipboard.ts';
import { effective, loadConfig, updateConfig } from './config.ts';
import { Context, describeError } from './context.ts';
import { CliError, event, formatDate, info, isMachine, printJson, progressReporter, table, useMachineProgress } from './output.ts';
import { notify } from './notify.ts';
import { ask, readStdin } from './prompt.ts';
import { createPublicLink } from './share.ts';
import { sendTree, type TreeResult } from './tree.ts';
import { downloadTo, expandPaths, fileSource } from './transfer.ts';

const program = new Command();

program
  .name('relay')
  .description('Envia e recebe arquivos criptografados entre o computador e o celular (Relay).')
  .version('1.0.0')
  .showHelpAfterError();

program.hook('preAction', (_, action) => useMachineProgress(Boolean(action.opts().json)));

function line(value: unknown): void {
  process.stdout.write(`${JSON.stringify(value)}\n`);
}

function messageJson(message: Message, folderPath?: string) {
  return {
    id: message.id,
    folderId: message.folderId,
    folder: folderPath,
    type: message.type,
    text: message.text,
    createdAt: message.createdAt,
    isFavorite: message.isFavorite,
    files: message.attachments.map((file) => fileJson(file, folderPath)),
    listItems: message.listItems.map((item) => ({ text: item.text, checked: item.checked })),
  };
}

function byNewest(a: { createdAt: string | null; id: string }, b: { createdAt: string | null; id: string }): number {
  return (b.createdAt ?? '').localeCompare(a.createdAt ?? '') || Number(b.id) - Number(a.id);
}

async function sendFolders(paths: string[], options: { to?: string; notify?: boolean; json?: boolean }): Promise<void> {
  const context = await Context.open();
  const parent = options.to ? await context.requireFolder(options.to) : null;
  const total: TreeResult = { sent: 0, skipped: 0, failed: [] };
  for (const path of paths) {
    const result = await sendTree(context, path, {
      parent,
      jobs: 4,
      onStep: (done, count, label) => {
        if (options.json) event({ event: 'progress', name: label, done, total: count, unit: 'files' });
        else if (done % 25 === 0 || done === count) info(`${done}/${count}  ${label}`);
      },
    });
    total.sent += result.sent;
    total.skipped += result.skipped;
    total.failed.push(...result.failed);
  }
  if (options.json) printJson(total);
  else info(`${total.sent} enviado(s), ${total.skipped} já estavam no Relay, ${total.failed.length} com erro.`);
  for (const failure of total.failed) info(`✗ ${failure.path}: ${failure.reason}`);
  if (total.failed.length > 0) throw new CliError('Alguns arquivos não foram enviados. Rode o mesmo comando de novo para completar.');
  if (options.notify) await notify('Enviado para o celular', `${total.sent} arquivos`);
}

async function notifyingFailure(title: string, enabled: boolean | undefined, action: () => Promise<void>): Promise<void> {
  try {
    await action();
  } catch (error) {
    if (enabled) await notify(title, describeError(error), 'dialog-error');
    throw error;
  }
}

async function deliverLinks(urls: string[], label: string, options: { copy: boolean; notify?: boolean; json?: boolean }): Promise<void> {
  if (options.copy) await copyText(urls.join('\n'));
  if (options.json) printJson({ urls });
  else process.stdout.write(`${urls.join('\n')}\n`);
  if (options.notify) await notify(options.copy ? 'Link copiado, vale 5 minutos' : 'Link criado, vale 5 minutos', label, 'edit-copy');
}

function fileRow(file: FileItem, folderPath: string): string[] {
  return [`#${file.id}`, file.name ?? '🔒', formatBytes(file.size), formatDate(file.createdAt), folderPath];
}

function fileJson(file: FileItem, folderPath?: string) {
  return { id: file.id, name: file.name, size: file.size, mimeType: file.mimeType, kind: file.kind, createdAt: file.createdAt, folderId: file.folderId, folder: folderPath };
}

program
  .command('login')
  .description('Conecta este computador à sua conta (cria um token de API só para arquivos).')
  .option('-s, --server <url>', 'endereço da API (ex.: https://manage.seudominio.com)')
  .option('-e, --email <email>', 'e-mail da conta')
  .option('-t, --token <token>', 'usar um token de API já criado (manage_...)')
  .option('--password-stdin', 'ler a senha da entrada padrão')
  .option('--json', 'saída em JSON')
  .action(async (options: { server?: string; email?: string; token?: string; passwordStdin?: boolean; json?: boolean }) => {
    const config = await loadConfig();
    const server = normalizeBaseUrl(options.server ?? config.server ?? (await ask('Servidor da API: ')));
    let token = options.token;
    if (!token) {
      const email = options.email ?? (await ask('E-mail: '));
      const password = options.passwordStdin ? (await readStdin()).replace(/\r?\n$/, '') : await ask('Senha: ', { hidden: true });
      const session = await login(server, email, password);
      const sessionApi = new ApiClient({ baseUrl: server, credentials: { kind: 'bearer', token: session.token } });
      const created = await createApiToken(sessionApi, `CLI (${hostname()})`);
      token = created.plainTextToken;
      await logout(sessionApi).catch(() => undefined);
    }
    const api = new ApiClient({ baseUrl: server, credentials: { kind: 'apiToken', token } });
    await api.get('channels');
    await updateConfig((stored) => {
      stored.server = server;
      stored.token = token;
    });
    const hasKey = Boolean(effective(await loadConfig()).key);
    if (options.json) return printJson({ server, loggedIn: true, hasKey });
    info('✓ Conectado.');
    if (!hasKey) info('Agora configure a chave de criptografia com: relay pair');
  });

program
  .command('logout')
  .description('Remove o token e a chave salvos neste computador.')
  .option('--json', 'saída em JSON')
  .action(async (options: { json?: boolean }) => {
    await updateConfig((config) => {
      delete config.token;
      delete config.key;
    });
    if (options.json) return printJson({ loggedIn: false });
    info('✓ Token e chave removidos deste computador. Revogue o token no app web se quiser invalidá-lo.');
  });

program
  .command('pair')
  .description('Recebe a chave de criptografia do celular digitando um código no app.')
  .option('--json', 'uma linha JSON com o código e outra com a impressão digital ao receber')
  .action(async (options: { json?: boolean }) => {
    const context = await Context.open({ needsKey: false });
    const request = await PairingRequest.start(context.service.api, `CLI (${hostname()})`);
    if (options.json) {
      line({ code: request.code, expiresAt: request.expiresAt.toISOString() });
    } else {
      info('\nNo celular, abra o Relay → Ajustes → Conectar computador e digite o código:\n');
      info(`    ${request.code}\n`);
      info('Aguardando o celular… (Ctrl+C para cancelar)');
    }
    const abort = new AbortController();
    const stop = () => {
      abort.abort();
      void request.cancel().finally(() => process.exit(130));
    };
    process.once('SIGINT', stop);
    process.once('SIGTERM', stop);
    const key = await request.waitForKey(abort.signal);
    await updateConfig((config) => {
      config.key = key.encoded;
    });
    const fingerprint = await key.fingerprint();
    if (options.json) line({ fingerprint });
    else info(`✓ Chave recebida. Impressão digital: ${fingerprint}`);
  });

const keyCommand = program.command('key').description('Gerencia a chave de criptografia local.');

keyCommand
  .command('set [key]')
  .description('Define a chave colando o valor em base64 (mostrado no app em Ajustes → Chave). Use "-" para ler da entrada padrão.')
  .option('--json', 'saída em JSON')
  .action(async (value: string | undefined, options: { json?: boolean }) => {
    const typed = value === '-' ? await readStdin() : value ?? (await ask('Chave (base64): ', { hidden: true }));
    const key = RelayKey.fromBase64(typed);
    await updateConfig((config) => {
      config.key = key.encoded;
    });
    const fingerprint = await key.fingerprint();
    if (options.json) return printJson({ fingerprint });
    info(`✓ Chave salva. Impressão digital: ${fingerprint}`);
  });

keyCommand
  .command('show')
  .description('Mostra a impressão digital da chave (para conferir com o app).')
  .action(async () => {
    const { key } = effective(await loadConfig());
    if (!key) throw new CliError('Nenhuma chave configurada.');
    process.stdout.write(`${await RelayKey.fromBase64(key).fingerprint()}\n`);
  });

program
  .command('status')
  .description('Mostra servidor, conexão e chave configurados.')
  .option('--json', 'saída em JSON')
  .action(async (options: { json?: boolean }) => {
    const settings = effective(await loadConfig());
    if (options.json) {
      const fingerprint = settings.key ? await RelayKey.fromBase64(settings.key).fingerprint().catch(() => null) : null;
      let connection: { ok: boolean; folders?: number; error?: string } | null = null;
      if (settings.server && settings.token) {
        try {
          const context = await Context.open({ needsKey: false });
          connection = { ok: true, folders: (await context.service.folders()).length };
        } catch (error) {
          connection = { ok: false, error: describeError(error) };
        }
      }
      return printJson({ server: settings.server, loggedIn: Boolean(settings.server && settings.token), key: fingerprint, defaultFolder: settings.defaultFolder, connection });
    }
    info(`Servidor:      ${settings.server ?? '(não configurado)'}`);
    info(`Token:         ${settings.token ? `${settings.token.slice(0, 12)}…` : '(não configurado)'}`);
    info(`Chave:         ${settings.key ? await RelayKey.fromBase64(settings.key).fingerprint() : '(não configurada)'}`);
    info(`Pasta padrão:  ${settings.defaultFolder}`);
    if (settings.server && settings.token) {
      const context = await Context.open({ needsKey: false });
      const folders = await context.service.folders();
      const readable = folders.filter((folder) => folder.name !== null).length;
      info(`Conexão:       ok (${folders.length} pastas${settings.key ? `, ${readable} legíveis com esta chave` : ''})`);
    }
  });

program
  .command('folders')
  .alias('pastas')
  .description('Lista as pastas.')
  .option('--json', 'saída em JSON')
  .action(async (options: { json?: boolean }) => {
    const context = await Context.open();
    const { folders, files } = await context.load();
    const counts = new Map<string, number>();
    for (const file of files) counts.set(file.folderId, (counts.get(file.folderId) ?? 0) + 1);
    const rows = folders
      .map((folder) => ({ folder, path: context.folderPath(folder, folders) }))
      .sort((a, b) => a.path.localeCompare(b.path, 'pt-BR'));
    if (options.json) {
      printJson(rows.map(({ folder, path }) => ({ id: folder.id, name: folder.name, path, parentId: folder.parentId, isSecure: folder.isSecure, files: counts.get(folder.id) ?? 0 })));
      return;
    }
    if (rows.length === 0) return info('Nenhuma pasta ainda.');
    process.stdout.write(`${table(rows.map(({ folder, path }) => [`#${folder.id}`, folder.isSecure ? `🔒 ${path}` : path, `${counts.get(folder.id) ?? 0} arquivos`]))}\n`);
  });

program
  .command('ls [folder]')
  .description('Lista os arquivos de uma pasta (padrão: pasta de transferências). Use --all para todos.')
  .option('-a, --all', 'todos os arquivos de todas as pastas')
  .option('-n, --limit <n>', 'máximo de linhas', (value) => Number.parseInt(value, 10))
  .option('--json', 'saída em JSON')
  .action(async (folderReference: string | undefined, options: { all?: boolean; limit?: number; json?: boolean }) => {
    const context = await Context.open();
    const { folders, files } = await context.load();
    let scope = files;
    if (!options.all) {
      const folder = folderReference ? await context.requireFolder(folderReference) : await context.findFolder(context.defaultFolderName);
      if (!folder) return info(`A pasta "${context.defaultFolderName}" ainda não existe. Envie algo com: relay send <arquivo>`);
      scope = files.filter((file) => file.folderId === folder.id);
    }
    if (options.limit) scope = scope.slice(0, options.limit);
    const pathOf = (file: FileItem) => {
      const folder = folders.find((item) => item.id === file.folderId);
      return folder ? context.folderPath(folder, folders) : '';
    };
    if (options.json) return printJson(scope.map((file) => fileJson(file, pathOf(file))));
    if (scope.length === 0) return info('Nenhum arquivo.');
    process.stdout.write(`${table(scope.map((file) => fileRow(file, pathOf(file))))}\n`);
  });

program
  .command('send <paths...>')
  .alias('enviar')
  .description('Envia arquivos para o celular (padrão: pasta de transferências).')
  .option('-t, --to <folder>', 'pasta de destino (nome, caminho Pai/Filha ou #id)')
  .option('-m, --message <text>', 'texto junto com o arquivo')
  .option('-r, --recursive', 'enviar o conteúdo de pastas')
  .option('-k, --keep-folders', 'recriar no Relay a pasta e as subpastas enviadas')
  .option('--notify', 'mostrar uma notificação na área de trabalho')
  .option('--json', 'saída em JSON')
  .action(async (paths: string[], options: { to?: string; message?: string; recursive?: boolean; keepFolders?: boolean; notify?: boolean; json?: boolean }) => {
    if (options.keepFolders) {
      if (options.message) throw new CliError('Use --message só sem --keep-folders.');
      await notifyingFailure('Falha ao enviar para o celular', options.notify, () => sendFolders(paths, options));
      return;
    }
    const sent: unknown[] = [];
    const names: string[] = [];
    try {
      const context = await Context.open();
      const files = await expandPaths(paths, Boolean(options.recursive));
      const folder = await context.targetFolder(options.to);
      for (const path of files) {
        const source = await fileSource(path);
        const progress = options.json && !isMachine() ? null : progressReporter(source.name);
        try {
          const message = await context.service.sendFile(folder, source, { onProgress: progress?.update, text: options.message });
          progress?.done(`→ ${folder.name}`, path);
          names.push(source.name);
          sent.push(...message.attachments.map((file) => fileJson(file, folder.name ?? undefined)));
        } finally {
          await source.close();
        }
      }
    } catch (error) {
      if (options.notify) {
        const partial = names.length > 0 ? `${names.length} arquivo(s) enviado(s) antes do erro. ` : '';
        await notify('Falha ao enviar para o celular', `${partial}${describeError(error)}`, 'dialog-error');
      }
      throw error;
    }
    if (options.notify) {
      if (names.length === 0) await notify('Nada para enviar', 'Nenhum arquivo encontrado na seleção.');
      else await notify('Enviado para o celular', names.length === 1 ? names[0]! : `${names.length} arquivos`);
    }
    if (options.json) printJson(sent);
  });

program
  .command('note [text...]')
  .alias('nota')
  .description('Envia um texto (use "-" para ler da entrada padrão).')
  .option('-t, --to <folder>', 'pasta de destino')
  .option('--notify', 'mostrar uma notificação na área de trabalho')
  .option('--json', 'saída em JSON')
  .action(async (words: string[], options: { to?: string; notify?: boolean; json?: boolean }) => {
    let text = words.join(' ');
    if (!text || text === '-') text = await readStdin();
    if (!text.trim()) throw new CliError('Texto vazio.');
    await notifyingFailure('Falha ao enviar para o celular', options.notify, async () => {
      const context = await Context.open();
      const folder = await context.targetFolder(options.to);
      const note = text.replace(/\n$/, '');
      const sent = await context.service.sendNote(folder, note);
      if (options.json) printJson(messageJson(sent, folder.name ?? undefined));
      else info(`✓ Nota enviada → ${folder.name}`);
      if (options.notify) await notify('Enviado para o celular', note.length > 120 ? `${note.slice(0, 117)}…` : note);
    });
  });

program
  .command('get [files...]')
  .alias('baixar')
  .description('Baixa arquivos pelo nome ou #id.')
  .option('-f, --folder <folder>', 'procurar só nesta pasta')
  .option('-o, --out <dir>', 'pasta de saída', '.')
  .option('-l, --latest [n]', 'baixar os N arquivos mais recentes da pasta', (value) => Number.parseInt(value, 10))
  .option('--json', 'saída em JSON')
  .action(async (references: string[], options: { folder?: string; out: string; latest?: number | boolean; json?: boolean }) => {
    const context = await Context.open();
    const { folders, files } = await context.load();
    let selected: FileItem[];
    if (options.latest) {
      const folder = options.folder ? await context.requireFolder(options.folder) : await context.findFolder(context.defaultFolderName);
      if (!folder) throw new CliError('Pasta não encontrada.');
      const count = typeof options.latest === 'number' && options.latest > 0 ? options.latest : 1;
      selected = files.filter((file) => file.folderId === folder.id).slice(0, count);
    } else {
      if (references.length === 0) throw new CliError('Informe arquivos ou use --latest.');
      selected = await context.resolveFiles(references, options.folder);
    }
    if (selected.length === 0) return info('Nenhum arquivo para baixar.');
    const directory = resolve(options.out);
    await mkdir(directory, { recursive: true });
    const saved: unknown[] = [];
    for (const file of selected) {
      const path = await downloadTo(context.service, file, context.isSecure(file.folderId, folders), directory, options.json);
      saved.push({ ...fileJson(file), path });
    }
    if (options.json) printJson(saved);
  });

program
  .command('pull [folder]')
  .alias('receber')
  .description('Baixa o que chegou na pasta desde o último pull (padrão: pasta de transferências).')
  .option('-o, --out <dir>', 'pasta de saída', '.')
  .option('--delete', 'apagar do servidor depois de baixar (mover para o PC)')
  .option('-w, --watch [seconds]', 'continuar verificando a cada N segundos (padrão 10)', (value) => Number.parseInt(value, 10))
  .option('--notify', 'mostrar uma notificação a cada arquivo recebido')
  .option('--json', 'saída em JSON (uma linha por arquivo)')
  .action(async (folderReference: string | undefined, options: { out: string; delete?: boolean; watch?: number | boolean; notify?: boolean; json?: boolean }) => {
    const directory = resolve(options.out);
    await mkdir(directory, { recursive: true });
    const interval = typeof options.watch === 'number' && options.watch > 0 ? options.watch : 10;
    const runOnce = async (): Promise<{ count: number; syncedAt: string | null }> => {
      const context = await Context.open();
      const folder = folderReference ? await context.requireFolder(folderReference) : await context.targetFolder(undefined);
      const { files, syncedAt } = await context.load();
      const stateKey = `${effective(context.config).server}#${folder.id}`;
      const pulled = new Set(context.config.pulled?.[stateKey] ?? []);
      const pending = files.filter((file) => file.folderId === folder.id && !pulled.has(file.id)).reverse();
      for (const file of pending) {
        const path = await downloadTo(context.service, file, folder.isSecure, directory, options.json);
        if (options.delete) await context.service.deleteFiles([file.id]);
        pulled.add(file.id);
        const current = new Set(files.filter((item) => item.folderId === folder.id).map((item) => item.id));
        await updateConfig((config) => {
          config.pulled ??= {};
          config.pulled[stateKey] = [...pulled].filter((id) => current.has(id) || id === file.id);
        });
        if (options.json) process.stdout.write(`${JSON.stringify({ ...fileJson(file, folder.name ?? undefined), path })}\n`);
        if (options.notify) await notify('Chegou do celular', path);
      }
      return { count: pending.length, syncedAt };
    };
    if (!options.watch) {
      await notifyingFailure('Falha ao receber do celular', options.notify, async () => {
        const { count } = await runOnce();
        if (count > 0) return;
        if (!options.json) info('Nada novo.');
        if (options.notify) await notify('Nada novo do celular', 'Tudo o que chegou já foi baixado.');
      });
      return;
    }
    info(`Observando a cada ${interval}s… (Ctrl+C para parar)`);
    let since: string | null = null;
    for (;;) {
      try {
        const delta: { messages: unknown[]; syncedAt: string | null } | null = since ? await (await Context.open()).service.sync(since) : null;
        if (!delta || delta.messages.length > 0) since = (await runOnce()).syncedAt;
        else since = delta.syncedAt ?? since;
      } catch (error) {
        info(`! ${describeError(error)}`);
      }
      await new Promise((done) => setTimeout(done, interval * 1000));
    }
  });

program
  .command('copy [folder]')
  .alias('copiar')
  .description('Copia o último item recebido para a área de transferência: texto, imagem ou arquivo.')
  .option('-i, --id <message>', 'copiar esta mensagem em vez da última')
  .option('--notify', 'mostrar uma notificação na área de trabalho')
  .option('--json', 'saída em JSON')
  .action(async (folderReference: string | undefined, options: { id?: string; notify?: boolean; json?: boolean }) => {
    await notifyingFailure('Falha ao copiar', options.notify, async () => {
      const context = await Context.open();
      const { folder, message } = options.id ? await context.messageById(options.id) : await context.latestMessage(folderReference);
      let summary: string;
      if (message.attachments.length === 0) {
        await copyText(message.text!);
        summary = message.text!.length > 80 ? `${message.text!.slice(0, 80)}…` : message.text!;
      } else {
        const directory = join(process.env.XDG_CACHE_HOME || join(homedir(), '.cache'), 'relay', 'clipboard');
        await rm(directory, { recursive: true, force: true });
        await mkdir(directory, { recursive: true, mode: 0o700 });
        const paths: string[] = [];
        for (const file of message.attachments) paths.push(await downloadTo(context.service, file, folder.isSecure, directory));
        const [first] = message.attachments;
        if (paths.length === 1 && isClipboardImage(first!.mimeType)) await copyImage(paths[0]!, first!.mimeType!, join(directory, '.imagem.png'));
        else await copyFiles(paths);
        summary = paths.length === 1 ? first!.name ?? 'Arquivo' : `${paths.length} arquivos`;
      }
      if (options.json) printJson({ copied: summary });
      else info('✓ Copiado para a área de transferência.');
      if (options.notify) await notify('Copiado do celular', summary, 'edit-copy');
    });
  });

program
  .command('messages [folder]')
  .alias('historico')
  .description('Lista as mensagens de uma pasta (textos e arquivos), mais recentes primeiro.')
  .option('-a, --all', 'mensagens de todas as pastas')
  .option('-n, --limit <n>', 'máximo de mensagens', (value) => Number.parseInt(value, 10))
  .option('--json', 'saída em JSON')
  .action(async (folderReference: string | undefined, options: { all?: boolean; limit?: number; json?: boolean }) => {
    const context = await Context.open();
    const { folders, messages } = await context.load();
    let scope = messages;
    if (!options.all) {
      const folder = folderReference ? await context.requireFolder(folderReference) : await context.findFolder(context.defaultFolderName);
      if (!folder) {
        if (options.json) return printJson([]);
        return info(`A pasta "${context.defaultFolderName}" ainda não existe.`);
      }
      scope = messages.filter((message) => message.folderId === folder.id);
    }
    scope = scope
      .filter((message) => message.attachments.length > 0 || Boolean(message.text?.trim()) || message.listItems.length > 0)
      .sort(byNewest);
    if (options.limit && options.limit > 0) scope = scope.slice(0, options.limit);
    const pathOf = (message: Message) => {
      const folder = folders.find((item) => item.id === message.folderId);
      return folder ? context.folderPath(folder, folders) : '';
    };
    if (options.json) return printJson(scope.map((message) => messageJson(message, pathOf(message))));
    if (scope.length === 0) return info('Nenhuma mensagem.');
    const summary = (message: Message) => {
      const names = message.attachments.map((file) => file.name ?? '🔒').join(', ');
      const text = (message.text ?? '').replace(/\s+/g, ' ').trim();
      const joined = [names, text].filter(Boolean).join(' · ');
      return joined.length > 80 ? `${joined.slice(0, 79)}…` : joined;
    };
    process.stdout.write(`${table(scope.map((message) => [`#${message.id}`, formatDate(message.createdAt), summary(message)]))}\n`);
  });

program
  .command('text [folder]')
  .alias('texto')
  .description('Mostra o texto do último item recebido (ex.: a transcrição de uma gravação).')
  .option('-f, --file <file>', 'texto da mensagem deste arquivo (nome ou #id)')
  .option('-c, --copy', 'copiar também para a área de transferência')
  .option('--json', 'saída em JSON')
  .action(async (folderReference: string | undefined, options: { file?: string; copy?: boolean; json?: boolean }) => {
    const context = await Context.open();
    let message;
    if (options.file) {
      const [file] = await context.resolveFiles([options.file], folderReference);
      const { messages } = await context.load();
      message = messages.find((item) => item.id === file!.messageId);
      if (!message) throw new CliError(`Mensagem do arquivo "${options.file}" não encontrada.`);
    } else {
      message = (await context.latestMessage(folderReference)).message;
    }
    const text = message.text?.trim() ?? '';
    const names = message.attachments.map((file) => file.name ?? '🔒');
    if (!text) throw new CliError(`${names.length > 0 ? `"${names.join('", "')}"` : 'O último item'} não tem texto.`);
    if (options.copy) await copyText(text);
    if (options.json) printJson({ id: message.id, text, files: message.attachments.map((file) => fileJson(file)), createdAt: message.createdAt });
    else process.stdout.write(`${text}\n`);
    if (options.copy) info('✓ Copiado para a área de transferência.');
  });

program
  .command('link [folder]')
  .description('Cria um link público de 5 minutos para o último arquivo recebido e copia o endereço.')
  .option('-i, --id <message>', 'usar esta mensagem em vez da última')
  .option('--no-copy', 'não copiar o endereço para a área de transferência')
  .option('--notify', 'mostrar uma notificação na área de trabalho')
  .option('--json', 'saída em JSON')
  .action(async (folderReference: string | undefined, options: { id?: string; copy: boolean; notify?: boolean; json?: boolean }) => {
    await notifyingFailure('Falha ao criar o link', options.notify, async () => {
      const context = await Context.open();
      const { folder, message } = options.id ? await context.messageById(options.id, true) : await context.latestMessage(folderReference, true);
      const directory = await mkdtemp(join(tmpdir(), 'relay-link-'));
      const urls: string[] = [];
      try {
        for (const file of message.attachments) {
          const path = await downloadTo(context.service, file, folder.isSecure, directory, options.json);
          urls.push((await createPublicLink(context.service.api, path, file.name ?? 'arquivo', file.mimeType)).url);
        }
      } finally {
        await rm(directory, { recursive: true, force: true });
      }
      await deliverLinks(urls, urls.length === 1 ? message.attachments[0]!.name ?? 'Arquivo' : `${urls.length} arquivos`, options);
    });
  });

program
  .command('share <files...>')
  .alias('compartilhar')
  .description('Cria um link público de 5 minutos para arquivos deste computador e copia o endereço.')
  .option('-n, --name <name>', 'nome mostrado no link (só com um arquivo)')
  .option('--no-copy', 'não copiar o endereço para a área de transferência')
  .option('--notify', 'mostrar uma notificação na área de trabalho')
  .option('--json', 'saída em JSON')
  .action(async (paths: string[], options: { name?: string; copy: boolean; notify?: boolean; json?: boolean }) => {
    await notifyingFailure('Falha ao criar o link', options.notify, async () => {
      if (options.name && paths.length > 1) throw new CliError('Use --name com um arquivo só.');
      const files = await expandPaths(paths, false);
      const context = await Context.open({ needsKey: false });
      const urls: string[] = [];
      for (const path of files) {
        const name = options.name ?? basename(path);
        urls.push((await createPublicLink(context.service.api, path, name, guessMimeType(name))).url);
      }
      await deliverLinks(urls, files.length === 1 ? options.name ?? basename(files[0]!) : `${files.length} arquivos`, options);
    });
  });

program
  .command('rm [files...]')
  .description('Apaga arquivos do servidor pelo nome ou #id (ou mensagens inteiras com --message).')
  .option('-f, --folder <folder>', 'procurar só nesta pasta')
  .option('-m, --message <ids...>', 'apagar estas mensagens (texto e arquivos)')
  .option('--json', 'saída em JSON')
  .action(async (references: string[], options: { folder?: string; message?: string[]; json?: boolean }) => {
    if (references.length === 0 && !options.message?.length) throw new CliError('Informe arquivos ou --message.');
    const context = await Context.open();
    const messages = await Promise.all((options.message ?? []).map(async (id) => (await context.messageById(id)).message));
    const files = references.length > 0 ? await context.resolveFiles(references, options.folder) : [];
    if (files.length > 0) await context.service.deleteFiles(files.map((file) => file.id));
    for (const message of messages) await context.service.deleteMessage(message.id);
    if (options.json) return printJson({ files: files.map((file) => file.id), messages: messages.map((message) => message.id) });
    if (files.length > 0) info(`✓ ${files.length} arquivo(s) apagado(s).`);
    if (messages.length > 0) info(`✓ ${messages.length} mensagem(ns) apagada(s).`);
  });

program
  .command('mkdir <name>')
  .description('Cria uma pasta.')
  .option('-p, --parent <folder>', 'pasta pai')
  .option('--json', 'saída em JSON')
  .action(async (name: string, options: { parent?: string; json?: boolean }) => {
    const context = await Context.open();
    const parent = options.parent ? await context.requireFolder(options.parent) : null;
    const folder = await context.service.createFolder(name, { parentId: parent?.id ?? null, isSecure: parent?.isSecure ?? false });
    if (options.json) return printJson({ id: folder.id, name: folder.name, parentId: folder.parentId, isSecure: folder.isSecure });
    info(`✓ Pasta criada: ${folder.name} (#${folder.id})`);
  });

program
  .command('config')
  .description('Ajusta preferências.')
  .addOption(new Option('--default-folder <name>', 'pasta usada por send/pull/ls quando nenhuma é informada'))
  .addOption(new Option('--server <url>', 'endereço da API'))
  .action(async (options: { defaultFolder?: string; server?: string }) => {
    const config = await updateConfig((stored) => {
      if (options.defaultFolder) stored.defaultFolder = options.defaultFolder;
      if (options.server) stored.server = normalizeBaseUrl(options.server);
    });
    const settings = effective(config);
    info(`Servidor: ${settings.server ?? '(não configurado)'}\nPasta padrão: ${settings.defaultFolder}`);
  });

program.parseAsync().catch((error: unknown) => {
  if (error instanceof Error && error.name === 'AbortError') process.exit(130);
  event({ event: 'error', message: describeError(error) });
  info(`✗ ${describeError(error)}`);
  process.exit(1);
});
