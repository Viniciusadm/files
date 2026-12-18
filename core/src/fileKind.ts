import * as wasm from './wasm/index.ts';

export type FileKind = 'image' | 'video' | 'audio' | 'pdf' | 'archive' | 'code' | 'document' | 'link' | 'other';

const KINDS: readonly FileKind[] = ['image', 'video', 'audio', 'pdf', 'archive', 'code', 'document', 'link', 'other'];

function asKind(value: string): FileKind {
  return (KINDS as readonly string[]).includes(value) ? (value as FileKind) : 'other';
}

export function extensionOf(fileName: string): string {
  return wasm.extensionOf(fileName);
}

export function guessMimeType(fileName: string, hint?: string | null): string {
  return wasm.guessMimeType(fileName, hint ?? null);
}

export function classifyFile(fileName: string, mimeType?: string | null): FileKind {
  return asKind(wasm.classifyFile(fileName, mimeType ?? null));
}

export function normalizeKind(value: string | null | undefined, fileName: string, mimeType?: string | null): FileKind {
  return asKind(wasm.normalizeKind(value ?? null, fileName, mimeType ?? null));
}

export function formatBytes(bytes: number): string {
  return wasm.formatBytes(bytes);
}
