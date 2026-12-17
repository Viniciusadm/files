import assert from 'node:assert/strict';
import { it } from 'node:test';
import { publicUrl } from './share.ts';

it('puts public links outside the api prefix', () => {
  assert.equal(publicUrl('https://manage.example.com/api/', '/s/abc'), 'https://manage.example.com/s/abc');
});
