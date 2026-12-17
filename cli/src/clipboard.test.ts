import assert from 'node:assert/strict';
import { it } from 'node:test';
import { copiedFiles, isClipboardImage } from './clipboard.ts';

it('builds the list that file managers paste', () => {
  assert.equal(copiedFiles(['/tmp/a b.pdf', '/tmp/ação.txt']), 'copy\nfile:///tmp/a%20b.pdf\nfile:///tmp/a%C3%A7%C3%A3o.txt');
});

it('treats only common pictures as clipboard images', () => {
  assert.equal(isClipboardImage('image/JPEG'), true);
  assert.equal(isClipboardImage('image/svg+xml'), false);
  assert.equal(isClipboardImage('application/pdf'), false);
  assert.equal(isClipboardImage(null), false);
});
