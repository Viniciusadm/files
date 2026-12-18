/* tslint:disable */
/* eslint-disable */

export class GcmDecryptor {
    free(): void;
    [Symbol.dispose](): void;
    finish(): Uint8Array;
    constructor(raw: Uint8Array | number[]);
    update(chunk: Uint8Array | number[]): Uint8Array;
}

export class GcmEncryptor {
    free(): void;
    [Symbol.dispose](): void;
    finish(): Uint8Array;
    constructor(raw: Uint8Array | number[], iv?: Uint8Array | number[] | null);
    update(plain: Uint8Array | number[]): Uint8Array;
}

export class PairingKeyPair {
    free(): void;
    [Symbol.dispose](): void;
    constructor();
    publicKey(): Uint8Array;
    sharedKey(peer: Uint8Array | number[]): Uint8Array;
}

export function classifyFile(file_name: string, mime_type?: string | null): string;

export function decodeKey(value: string): Uint8Array;

export function decryptEnvelope(raw: Uint8Array | number[], json: string): Uint8Array;

export function encryptEnvelope(raw: Uint8Array | number[], plain: Uint8Array | number[], version: number): string;

export function extensionOf(file_name: string): string;

export function fingerprint(raw: Uint8Array | number[]): string;

export function formatBytes(bytes: number): string;

export function guessMimeType(file_name: string, hint?: string | null): string;

export function looksLikeEnvelope(value: string): boolean;

export function normalizeKind(value: string | null | undefined, file_name: string, mime_type?: string | null): string;

export function normalizePairingCode(value: string): string;

export function pairingCode(public_key: Uint8Array | number[]): string;

export function parseEnvelope(value: string): string | undefined;

export function pbkdf2Sha256(password: Uint8Array | number[], salt: Uint8Array | number[], iterations: number): Uint8Array;

export function randomBytes(length: number): Uint8Array;

export type InitInput = RequestInfo | URL | Response | BufferSource | WebAssembly.Module;

export interface InitOutput {
    readonly memory: WebAssembly.Memory;
    readonly __wbg_gcmdecryptor_free: (a: number, b: number) => void;
    readonly __wbg_gcmencryptor_free: (a: number, b: number) => void;
    readonly __wbg_pairingkeypair_free: (a: number, b: number) => void;
    readonly classifyFile: (a: number, b: number, c: number, d: number) => [number, number];
    readonly decodeKey: (a: number, b: number) => [number, number, number, number];
    readonly decryptEnvelope: (a: number, b: number, c: number, d: number) => [number, number, number, number];
    readonly encryptEnvelope: (a: number, b: number, c: number, d: number, e: number) => [number, number, number, number];
    readonly extensionOf: (a: number, b: number) => [number, number];
    readonly fingerprint: (a: number, b: number) => [number, number];
    readonly formatBytes: (a: number) => [number, number];
    readonly gcmdecryptor_finish: (a: number) => [number, number, number, number];
    readonly gcmdecryptor_new: (a: number, b: number) => [number, number, number];
    readonly gcmdecryptor_update: (a: number, b: number, c: number) => [number, number, number, number];
    readonly gcmencryptor_finish: (a: number) => [number, number, number, number];
    readonly gcmencryptor_new: (a: number, b: number, c: number, d: number) => [number, number, number];
    readonly gcmencryptor_update: (a: number, b: number, c: number) => [number, number, number, number];
    readonly guessMimeType: (a: number, b: number, c: number, d: number) => [number, number];
    readonly looksLikeEnvelope: (a: number, b: number) => number;
    readonly normalizeKind: (a: number, b: number, c: number, d: number, e: number, f: number) => [number, number];
    readonly normalizePairingCode: (a: number, b: number) => [number, number];
    readonly pairingCode: (a: number, b: number) => [number, number];
    readonly pairingkeypair_new: () => number;
    readonly pairingkeypair_publicKey: (a: number) => [number, number];
    readonly pairingkeypair_sharedKey: (a: number, b: number, c: number) => [number, number, number, number];
    readonly parseEnvelope: (a: number, b: number) => [number, number];
    readonly pbkdf2Sha256: (a: number, b: number, c: number, d: number, e: number) => [number, number];
    readonly randomBytes: (a: number) => [number, number];
    readonly __wbindgen_exn_store: (a: number) => void;
    readonly __externref_table_alloc: () => number;
    readonly __wbindgen_externrefs: WebAssembly.Table;
    readonly __wbindgen_malloc: (a: number, b: number) => number;
    readonly __wbindgen_realloc: (a: number, b: number, c: number, d: number) => number;
    readonly __wbindgen_free: (a: number, b: number, c: number) => void;
    readonly __externref_table_dealloc: (a: number) => void;
    readonly __wbindgen_start: () => void;
}

export type SyncInitInput = BufferSource | WebAssembly.Module;

/**
 * Instantiates the given `module`, which can either be bytes or
 * a precompiled `WebAssembly.Module`.
 *
 * @param {{ module: SyncInitInput }} module - Passing `SyncInitInput` directly is deprecated.
 *
 * @returns {InitOutput}
 */
export function initSync(module: { module: SyncInitInput } | SyncInitInput): InitOutput;

/**
 * If `module_or_path` is {RequestInfo} or {URL}, makes a request and
 * for everything else, calls `WebAssembly.instantiate` directly.
 *
 * @param {{ module_or_path: InitInput | Promise<InitInput> }} module_or_path - Passing `InitInput` directly is deprecated.
 *
 * @returns {Promise<InitOutput>}
 */
export default function __wbg_init (module_or_path?: { module_or_path: InitInput | Promise<InitInput> } | InitInput | Promise<InitInput>): Promise<InitOutput>;
