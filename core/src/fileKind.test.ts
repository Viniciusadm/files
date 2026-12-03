import { describe, expect, it } from 'vitest';
import { classifyFile, extensionOf, formatBytes, guessMimeType, normalizeKind } from './fileKind.ts';

describe('extensionOf', () => {
  it('returns the lowercase extension after the last dot', () => {
    expect(extensionOf('foto.JPG')).toBe('jpg');
    expect(extensionOf('backup.tar.gz')).toBe('gz');
  });

  it('ignores dotfiles, names without extension and trailing dots', () => {
    expect(extensionOf('.bashrc')).toBe('');
    expect(extensionOf('README')).toBe('');
    expect(extensionOf('arquivo.')).toBe('');
    expect(extensionOf('')).toBe('');
  });
});

describe('guessMimeType', () => {
  it('prefers a specific hint', () => {
    expect(guessMimeType('a.png', 'image/x-custom')).toBe('image/x-custom');
  });

  it('falls back to the extension table when the hint is missing or generic', () => {
    expect(guessMimeType('a.PNG')).toBe('image/png');
    expect(guessMimeType('a.mkv', null)).toBe('video/x-matroska');
    expect(guessMimeType('a.docx', 'application/octet-stream')).toBe('application/vnd.openxmlformats-officedocument.wordprocessingml.document');
    expect(guessMimeType('a.7z', '')).toBe('application/x-7z-compressed');
  });

  it('returns octet-stream for unknown extensions', () => {
    expect(guessMimeType('a.xyz')).toBe('application/octet-stream');
    expect(guessMimeType('semextensao')).toBe('application/octet-stream');
  });
});

describe('classifyFile', () => {
  it('uses the mime type family first', () => {
    expect(classifyFile('x.bin', 'image/png')).toBe('image');
    expect(classifyFile('x.bin', 'VIDEO/MP4')).toBe('video');
    expect(classifyFile('x.bin', 'audio/ogg')).toBe('audio');
    expect(classifyFile('x.bin', 'application/pdf')).toBe('pdf');
  });

  it('classifies by extension when the mime is unknown', () => {
    expect(classifyFile('relatorio.pdf')).toBe('pdf');
    expect(classifyFile('a.zip')).toBe('archive');
    expect(classifyFile('a.tar.gz')).toBe('archive');
    expect(classifyFile('main.kt')).toBe('code');
    expect(classifyFile('dados.json', 'application/json')).toBe('code');
    expect(classifyFile('planilha.xlsx')).toBe('document');
    expect(classifyFile('notas.txt')).toBe('document');
  });

  it('treats text and document mimes as documents', () => {
    expect(classifyFile('x', 'text/plain')).toBe('document');
    expect(classifyFile('x', 'application/vnd.oasis.opendocument.text')).toBe('document');
  });

  it('returns other for anything else', () => {
    expect(classifyFile('app.apk', 'application/vnd.android.package-archive')).toBe('other');
    expect(classifyFile('x')).toBe('other');
  });
});

describe('normalizeKind', () => {
  it('keeps known kinds, including link', () => {
    expect(normalizeKind('link', 'a.png', 'image/png')).toBe('link');
    expect(normalizeKind('video', 'a.txt')).toBe('video');
  });

  it('reclassifies unknown or empty kinds', () => {
    expect(normalizeKind('other', 'a.png', 'image/png')).toBe('image');
    expect(normalizeKind('banana', 'a.zip')).toBe('archive');
    expect(normalizeKind(null, 'a.pdf')).toBe('pdf');
    expect(normalizeKind(undefined, 'a')).toBe('other');
  });
});

describe('formatBytes', () => {
  it('returns 0 B for zero, negative and invalid sizes', () => {
    expect(formatBytes(0)).toBe('0 B');
    expect(formatBytes(-10)).toBe('0 B');
    expect(formatBytes(Number.NaN)).toBe('0 B');
    expect(formatBytes(Number.POSITIVE_INFINITY)).toBe('0 B');
  });

  it('formats with pt-BR separators and one decimal below 100', () => {
    expect(formatBytes(1)).toBe('1 B');
    expect(formatBytes(1023)).toBe('1.023 B');
    expect(formatBytes(1024)).toBe('1 KB');
    expect(formatBytes(1536)).toBe('1,5 KB');
    expect(formatBytes(150 * 1024 + 700)).toBe('151 KB');
    expect(formatBytes(10 * 1024 ** 2 + 1)).toBe('10 MB');
    expect(formatBytes(2.25 * 1024 ** 3)).toBe('2,3 GB');
  });

  it('moves to the next unit when rounding reaches 1024', () => {
    expect(formatBytes(1024 ** 2 - 1)).toBe('1 MB');
    expect(formatBytes(1024 ** 3 - 1)).toBe('1 GB');
  });

  it('caps at TB', () => {
    expect(formatBytes(2000 * 1024 ** 4)).toBe('2.000 TB');
    expect(formatBytes(1024 ** 5)).toBe('1.024 TB');
  });
});
