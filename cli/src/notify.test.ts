import assert from 'node:assert/strict';
import { it } from 'node:test';
import { escapeMarkup } from './notify.ts';

it('escapes markup in notification bodies', () => {
  assert.equal(escapeMarkup('a <b> & c.txt'), 'a &lt;b&gt; &amp; c.txt');
});
