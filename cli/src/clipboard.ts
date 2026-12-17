import { spawn } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { CliError } from './output.ts';

const IMAGE_TARGETS = new Set(['image/png', 'image/jpeg', 'image/webp', 'image/gif', 'image/bmp']);

export function isClipboardImage(mimeType: string | null | undefined): boolean {
  return IMAGE_TARGETS.has((mimeType ?? '').toLowerCase());
}

export function copiedFiles(paths: string[]): string {
  return ['copy', ...paths.map((path) => pathToFileURL(path).href)].join('\n');
}

function run(command: string, args: string[], input?: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const child = spawn(command, args, { stdio: ['pipe', 'ignore', 'ignore'] });
    child.once('error', (error: NodeJS.ErrnoException) => {
      reject(new CliError(error.code === 'ENOENT' ? `O programa "${command}" não está instalado.` : error.message));
    });
    child.once('exit', (code) => {
      if (code === 0) resolve();
      else reject(new CliError(`Não foi possível usar a área de transferência (${command} saiu com ${code}).`));
    });
    child.stdin.on('error', () => undefined);
    child.stdin.end(input);
  });
}

export function copyText(text: string): Promise<void> {
  return run('xclip', ['-selection', 'clipboard'], text);
}

export function copyFiles(paths: string[]): Promise<void> {
  return run('xclip', ['-selection', 'clipboard', '-t', 'x-special/gnome-copied-files'], copiedFiles(paths));
}

export async function copyImage(path: string, mimeType: string, pngPath: string): Promise<void> {
  let source = path;
  if (mimeType.toLowerCase() !== 'image/png') {
    await run('convert', [`${path}[0]`, '-auto-orient', `png:${pngPath}`]);
    source = pngPath;
  }
  await run('xclip', ['-selection', 'clipboard', '-t', 'image/png', '-i', source]);
}
