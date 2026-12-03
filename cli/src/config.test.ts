import assert from 'node:assert/strict';
import { mkdtemp, readFile, rm, stat, writeFile } from 'node:fs/promises';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, describe, it } from 'node:test';
import { DEFAULT_FOLDER_NAME, configDir, effective, loadConfig, saveConfig, updateConfig } from './config.ts';

const VARIABLES = ['RELAY_CONFIG_DIR', 'XDG_CONFIG_HOME', 'RELAY_SERVER', 'RELAY_TOKEN', 'RELAY_KEY', 'RELAY_PIN', 'RELAY_FOLDER'];
let saved: Record<string, string | undefined> = {};
let directory = '';

beforeEach(async () => {
  saved = Object.fromEntries(VARIABLES.map((name) => [name, process.env[name]]));
  for (const name of VARIABLES) delete process.env[name];
  directory = await mkdtemp(join(tmpdir(), 'relay-config-'));
});

afterEach(async () => {
  for (const name of VARIABLES) {
    if (saved[name] === undefined) delete process.env[name];
    else process.env[name] = saved[name];
  }
  await rm(directory, { recursive: true, force: true });
});

describe('configDir', () => {
  it('prefers RELAY_CONFIG_DIR, then XDG_CONFIG_HOME, then ~/.config', { skip: process.platform === 'win32' }, () => {
    assert.equal(configDir(), join(homedir(), '.config', 'relay'));
    process.env.XDG_CONFIG_HOME = '/xdg';
    assert.equal(configDir(), join('/xdg', 'relay'));
    process.env.RELAY_CONFIG_DIR = '/custom';
    assert.equal(configDir(), '/custom');
  });
});

describe('config file', () => {
  it('returns an empty config when the file is missing or invalid', async () => {
    process.env.RELAY_CONFIG_DIR = join(directory, 'nested');
    assert.deepEqual(await loadConfig(), {});
    process.env.RELAY_CONFIG_DIR = directory;
    await writeFile(join(directory, 'config.json'), '{ quebrado');
    assert.deepEqual(await loadConfig(), {});
  });

  it('saves atomically with private permissions', async () => {
    process.env.RELAY_CONFIG_DIR = join(directory, 'a', 'b');
    await saveConfig({ server: 'https://x/api/', token: 't' });
    const path = join(directory, 'a', 'b', 'config.json');
    assert.equal(await readFile(path, 'utf8'), '{\n  "server": "https://x/api/",\n  "token": "t"\n}\n');
    if (process.platform !== 'win32') assert.equal((await stat(path)).mode & 0o777, 0o600);
    await assert.rejects(stat(`${path}.tmp`));
    assert.deepEqual(await loadConfig(), { server: 'https://x/api/', token: 't' });
  });

  it('updateConfig applies changes on top of the stored values', async () => {
    process.env.RELAY_CONFIG_DIR = directory;
    await saveConfig({ server: 's', key: 'k' });
    const updated = await updateConfig((config) => {
      config.token = 't';
      delete config.key;
    });
    assert.deepEqual(updated, { server: 's', token: 't' });
    assert.deepEqual(await loadConfig(), { server: 's', token: 't' });
  });
});

describe('effective', () => {
  it('uses stored values and the default folder', () => {
    assert.deepEqual(effective({ server: 's', token: 't', key: 'k' }), { server: 's', token: 't', key: 'k', pin: null, defaultFolder: DEFAULT_FOLDER_NAME });
    assert.deepEqual(effective({}), { server: null, token: null, key: null, pin: null, defaultFolder: 'Transferências' });
  });

  it('lets environment variables override the file', () => {
    process.env.RELAY_SERVER = 'env-s';
    process.env.RELAY_TOKEN = 'env-t';
    process.env.RELAY_KEY = 'env-k';
    process.env.RELAY_PIN = '1234';
    process.env.RELAY_FOLDER = 'Inbox';
    assert.deepEqual(effective({ server: 's', token: 't', key: 'k', defaultFolder: 'x' }), { server: 'env-s', token: 'env-t', key: 'env-k', pin: '1234', defaultFolder: 'Inbox' });
  });

  it('ignores empty environment variables', () => {
    process.env.RELAY_SERVER = '';
    assert.equal(effective({ server: 's' }).server, 's');
  });
});
