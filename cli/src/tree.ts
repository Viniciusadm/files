import type { FileItem, Folder } from '@relay/core';
import { readdir, stat } from 'node:fs/promises';
import { basename, dirname, join, relative, resolve, sep } from 'node:path';
import type { Context } from './context.ts';
import { describeError, normalize } from './context.ts';
import { CliError } from './output.ts';
import { fileSource } from './transfer.ts';

export interface TreeFile {
  path: string;
  folders: string[];
}

export interface TreeResult {
  sent: number;
  skipped: number;
  failed: Array<{ path: string; reason: string }>;
}

export async function scanTree(root: string): Promise<{ folders: string[][]; files: TreeFile[] }> {
  const base = resolve(root);
  const info = await stat(base).catch(() => null);
  if (!info) throw new CliError(`Caminho não encontrado: ${root}`);
  if (!info.isDirectory()) throw new CliError(`"${root}" não é uma pasta. Tire --keep-folders para enviar arquivos soltos.`);
  const entries = (await readdir(base, { withFileTypes: true, recursive: true }))
    .map((entry) => ({ entry, path: join(entry.parentPath, entry.name) }))
    .filter(({ path }) => !relative(base, path).split(sep).some((part) => part.startsWith('.')))
    .sort((a, b) => a.path.localeCompare(b.path, 'pt-BR'));
  const namesOf = (path: string) => [basename(base), ...relative(base, path).split(sep).filter(Boolean)];
  return {
    folders: [[basename(base)], ...entries.filter(({ entry }) => entry.isDirectory()).map(({ path }) => namesOf(path))],
    files: entries.filter(({ entry }) => entry.isFile()).map(({ path }) => ({ path, folders: namesOf(dirname(path)) })),
  };
}

export async function runPool<T>(items: T[], size: number, work: (item: T) => Promise<void>): Promise<void> {
  const queue = items.values();
  await Promise.all(Array.from({ length: Math.min(size, items.length) }, async () => {
    for (const item of queue) await work(item);
  }));
}

export async function sendTree(
  context: Context,
  root: string,
  options: { parent: Folder | null; jobs: number; onStep?: (done: number, total: number, path: string) => void },
): Promise<TreeResult> {
  const tree = await scanTree(root);
  const { folders, files } = await context.load();
  const known = [...folders];
  const byPath = new Map<string, Folder>();
  for (const names of [...tree.folders].sort((a, b) => a.length - b.length)) {
    const parent = names.length === 1 ? options.parent : byPath.get(names.slice(0, -1).join('/'))!;
    const name = names.at(-1)!;
    let folder = known.find((item) => item.parentId === (parent?.id ?? null) && item.name !== null && normalize(item.name) === normalize(name));
    if (!folder) {
      folder = await context.service.createFolder(name, { parentId: parent?.id ?? null, isSecure: parent?.isSecure ?? false });
      known.push(folder);
    }
    byPath.set(names.join('/'), folder);
  }
  context.invalidate();

  const existing = new Set(files.map((file: FileItem) => `${file.folderId}/${file.size}/${file.name}`));
  const result: TreeResult = { sent: 0, skipped: 0, failed: [] };
  let done = 0;
  await runPool(tree.files, options.jobs, async (file) => {
    const folder = byPath.get(file.folders.join('/'))!;
    const label = [...file.folders, basename(file.path)].join('/');
    try {
      const source = await fileSource(file.path);
      try {
        if (existing.has(`${folder.id}/${source.size}/${source.name}`)) {
          result.skipped++;
        } else {
          await context.service.sendFile(folder, source);
          result.sent++;
        }
      } finally {
        await source.close();
      }
    } catch (error) {
      result.failed.push({ path: label, reason: describeError(error) });
    }
    options.onStep?.(++done, tree.files.length, label);
  });
  return result;
}
