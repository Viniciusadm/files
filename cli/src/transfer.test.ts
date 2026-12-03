import assert from 'node:assert/strict';
import { mkdir, mkdtemp, readFile, readdir, rm, truncate as truncateFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, describe, it } from 'node:test';
import type { FileItem, RelayService } from '@relay/core';
import { availablePath, downloadTo, expandPaths, fileSource, safeFileName } from './transfer.ts';

let root = '';

before(async () => {
  root = await mkdtemp(join(tmpdir(), 'relay-transfer-'));
});

after(async () => {
  await rm(root, { recursive: true, force: true });
});

function file(overrides: Partial<FileItem> = {}): FileItem {
  return { id: '42', messageId: '1', folderId: '1', name: 'a.txt', mimeType: 'text/plain', size: 1, kind: 'document', extension: 'txt', url: '/x', createdAt: null, isFavorite: false, ...overrides };
}

describe('safeFileName', () => {
  it('replaces path separators and null bytes', () => {
    assert.equal(safeFileName('a/b\\c\0d.txt', file()), 'a_b_c_d.txt');
  });

  it('strips leading dots and spaces so files cannot escape or hide', () => {
    assert.equal(safeFileName('../segredo', file()), '_segredo');
    assert.equal(safeFileName('  .oculto.txt  ', file()), 'oculto.txt');
  });

  it('falls back to the id and extension', () => {
    assert.equal(safeFileName(null, file()), 'arquivo-42.txt');
    assert.equal(safeFileName('..', file()), 'arquivo-42.txt');
    assert.equal(safeFileName('   ', file({ extension: '' })), 'arquivo-42');
  });
});

describe('availablePath', () => {
  it('adds a counter before the extension when the name exists', async () => {
    const directory = join(root, 'available');
    await mkdir(directory);
    assert.equal(await availablePath(directory, 'foto.jpg'), join(directory, 'foto.jpg'));
    await writeFile(join(directory, 'foto.jpg'), '');
    await writeFile(join(directory, 'foto (1).jpg'), '');
    assert.equal(await availablePath(directory, 'foto.jpg'), join(directory, 'foto (2).jpg'));
    await writeFile(join(directory, 'LEIAME'), '');
    assert.equal(await availablePath(directory, 'LEIAME'), join(directory, 'LEIAME (1)'));
  });
});

describe('expandPaths', () => {
  it('expands folders recursively skipping hidden entries', async () => {
    const directory = join(root, 'tree');
    await mkdir(join(directory, 'sub', '.git'), { recursive: true });
    await writeFile(join(directory, 'a.txt'), 'a');
    await writeFile(join(directory, '.env'), 'x');
    await writeFile(join(directory, 'sub', 'b.txt'), 'b');
    await writeFile(join(directory, 'sub', '.git', 'c'), 'c');
    const result = await expandPaths([directory], true);
    assert.deepEqual(result.sort(), [join(directory, 'a.txt'), join(directory, 'sub', 'b.txt')]);
  });

  it('keeps explicit files, even hidden ones', async () => {
    const hidden = join(root, '.explicito');
    await writeFile(hidden, '');
    assert.deepEqual(await expandPaths([hidden], false), [hidden]);
  });

  it('requires -r for folders and reports missing paths', async () => {
    await assert.rejects(expandPaths([root], false), /Use -r/);
    await assert.rejects(expandPaths([join(root, 'nao-existe')], true), /Caminho não encontrado/);
  });
});

describe('fileSource', () => {
  it('reads arbitrary ranges of the file', async () => {
    const path = join(root, 'fonte.bin');
    await writeFile(path, Buffer.from('0123456789'));
    const source = await fileSource(path);
    try {
      assert.equal(source.name, 'fonte.bin');
      assert.equal(source.size, 10);
      assert.equal(Buffer.from(await source.read(3, 4)).toString(), '3456');
      assert.equal(Buffer.from(await source.read(0, 10)).toString(), '0123456789');
    } finally {
      await source.close();
    }
  });

  it('fails when the file shrinks during the upload', async () => {
    const path = join(root, 'encolhe.bin');
    await writeFile(path, Buffer.alloc(100));
    const source = await fileSource(path);
    try {
      await truncateFile(path, 10);
      await assert.rejects(source.read(0, 100), /mudou durante o envio/);
    } finally {
      await source.close();
    }
  });
});

describe('downloadTo', () => {
  function fakeService(chunks: string[], failAfter?: number): RelayService {
    return {
      async download(_file: FileItem, _secure: boolean, onData: (data: Uint8Array) => Promise<void> | void) {
        for (const [index, chunk] of chunks.entries()) {
          if (failAfter !== undefined && index === failAfter) throw new Error('conexão caiu');
          await onData(Buffer.from(chunk));
        }
      },
    } as unknown as RelayService;
  }

  it('writes through a .part file and picks a free name', async () => {
    const directory = join(root, 'downloads');
    await mkdir(directory);
    await writeFile(join(directory, 'nota.txt'), 'antiga');
    const path = await downloadTo(fakeService(['olá ', 'mundo']), file({ name: 'nota.txt' }), false, directory, true);
    assert.equal(path, join(directory, 'nota (1).txt'));
    assert.equal(await readFile(path, 'utf8'), 'olá mundo');
    assert.deepEqual((await readdir(directory)).sort(), ['nota (1).txt', 'nota.txt']);
  });

  it('removes the partial file when the download fails', async () => {
    const directory = join(root, 'falha');
    await mkdir(directory);
    await assert.rejects(downloadTo(fakeService(['a', 'b'], 1), file({ name: 'x.bin' }), false, directory, true), /conexão caiu/);
    assert.deepEqual(await readdir(directory), []);
  });
});
