import { base64ToBytes } from '../base64.ts';
import encoded from './bytes.ts';
import { initSync } from './relay_core.js';

initSync({ module: base64ToBytes(encoded) });

export * from './relay_core.js';
