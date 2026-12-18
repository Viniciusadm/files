import { execFileSync } from 'node:child_process';
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../..', import.meta.url));
const output = fileURLToPath(new URL('../src/wasm/', import.meta.url));
const env = { ...process.env, CARGO_TARGET_WASM32_UNKNOWN_UNKNOWN_RUSTFLAGS: '-C target-feature=+simd128' };
const run = (command, args) => execFileSync(command, args, { cwd: root, stdio: 'inherit', env });

run('cargo', ['build', '--profile', 'wasm', '--target', 'wasm32-unknown-unknown', '-p', 'relay-core']);
const work = await mkdtemp(join(tmpdir(), 'relay-wasm-'));
try {
  run('wasm-bindgen', ['--target', 'web', '--out-dir', work, join(root, 'target/wasm32-unknown-unknown/wasm/relay_core.wasm')]);
  const glue = (await readFile(join(work, 'relay_core.js'), 'utf8')).replace(
    "module_or_path = new URL('relay_core_bg.wasm', import.meta.url);",
    "throw new Error('Use initSync com os bytes embutidos.');",
  );
  if (glue.includes('import.meta.url')) throw new Error('A cola do wasm-bindgen ainda referencia import.meta.url.');
  const bytes = await readFile(join(work, 'relay_core_bg.wasm'));
  await writeFile(join(output, 'relay_core.js'), glue);
  await writeFile(join(output, 'relay_core.d.ts'), await readFile(join(work, 'relay_core.d.ts'), 'utf8'));
  await writeFile(join(output, 'bytes.ts'), `export default '${bytes.toString('base64')}';\n`);
  console.log(`relay_core.wasm: ${(bytes.length / 1024).toFixed(0)} KB`);
} finally {
  await rm(work, { recursive: true, force: true });
}
