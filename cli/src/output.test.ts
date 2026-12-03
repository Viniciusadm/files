import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { formatDate, table, truncate } from './output.ts';

describe('truncate', () => {
  it('pads short values to the width', () => {
    assert.equal(truncate('abc', 5), 'abc  ');
    assert.equal(truncate('abcde', 5), 'abcde');
  });

  it('cuts long values with an ellipsis keeping the width', () => {
    assert.equal(truncate('abcdefgh', 5), 'abcd…');
    assert.equal(truncate('abcdefgh', 5).length, 5);
  });
});

describe('table', () => {
  it('aligns columns and leaves the last one unpadded', () => {
    const output = table([
      ['#1', 'foto.jpg', '10 KB'],
      ['#100', 'a', '1 MB'],
    ]);
    assert.equal(output, '#1    foto.jpg  10 KB\n#100  a         1 MB');
  });

  it('handles empty input and ragged rows', () => {
    assert.equal(table([]), '');
    assert.equal(table([['a', 'b'], ['ccc']]), 'a    b\nccc');
  });
});

describe('formatDate', () => {
  it('formats dates in pt-BR', () => {
    const date = new Date(2026, 0, 2, 3, 4);
    assert.equal(formatDate(date.toISOString()), '02/01/2026, 03:04');
  });

  it('returns an empty string for missing or invalid dates', () => {
    assert.equal(formatDate(null), '');
    assert.equal(formatDate(''), '');
    assert.equal(formatDate('não é data'), '');
  });
});
