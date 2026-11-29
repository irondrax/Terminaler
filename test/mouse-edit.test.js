'use strict';
const test = require('node:test');
const assert = require('node:assert');
const M = require('../src/renderer/mouse-edit');

/** Kleiner Nachbau eines xterm-Buffers: Zeilen als Text, umgebrochene Zeilen mit wrapped=true. */
function fakeBuffer(rows, cols, cursor, type = 'normal') {
  const lines = rows.map(([text, wrapped]) => {
    const padded = text.padEnd(cols, ' ');
    return {
      isWrapped: !!wrapped,
      translateToString: (trim) => (trim ? padded.trimEnd() : padded),
      getCell: (x) => ({ getChars: () => (padded[x] === ' ' ? '' : padded[x]), getWidth: () => 1 }),
    };
  });
  return { type, baseY: 0, cursorX: cursor.x, cursorY: cursor.y, getLine: (y) => lines[y] };
}

const L = '\x1b[D';
const R = '\x1b[C';

test('Klick setzt den Cursor innerhalb des Befehls', () => {
  // "mint@pc:~$ " ist 11 Zeichen lang, Befehl "ls -la /etc", Cursor am Ende (Spalte 22)
  const buf = fakeBuffer([['mint@pc:~$ ls -la /etc']], 40, { x: 22, y: 0 });
  assert.strictEqual(M.clickSequence(buf, 40, 0, 14, false), L.repeat(8));
  // Klick hinter das Textende -> ans Ende (keine Bewegung)
  assert.strictEqual(M.clickSequence(buf, 40, 0, 35, false), '');
  // Klick in den Prompt -> an den Befehlsanfang
  assert.strictEqual(M.clickSequence(buf, 40, 0, 3, false), L.repeat(11));
  // Klick in eine andere Zeile -> nichts tun
  assert.strictEqual(M.clickSequence(buf, 40, 1, 3, false), null);
  // Application-Cursor-Modus nutzt andere Pfeiltasten
  assert.strictEqual(M.clickSequence(buf, 40, 0, 21, true), '\x1bOD');
});

test('Klick nach rechts und über umgebrochene Zeilen', () => {
  const buf = fakeBuffer([['mint@pc:~$ echo aaaaaaaa'], ['bbbbbbbb', true]], 24, { x: 11, y: 0 });
  // Cursor am Befehlsanfang, Klick in die zweite Zeile, Spalte 4 -> 13 + 4 = 17 Zeichen nach rechts
  assert.strictEqual(M.clickSequence(buf, 24, 1, 4, false), R.repeat(17));
});

test('Klick ohne Prompt oder in Vollbildprogrammen bewirkt nichts', () => {
  assert.strictEqual(M.clickSequence(fakeBuffer([['Do you want to continue? [Y/n]']], 40, { x: 30, y: 0 }), 40, 0, 5, false), null);
  assert.strictEqual(M.clickSequence(fakeBuffer([['mint@pc:~$ nano']], 40, { x: 15, y: 0 }, 'alternate'), 40, 0, 12, false), null);
});

test('Markierung im Befehl löschen', () => {
  const buf = fakeBuffer([['mint@pc:~$ ls -la /etc']], 40, { x: 22, y: 0 });
  // "-la " markiert (Spalten 14..18, Ende exklusiv): 4 Zeichen nach links bis Markierungsende, dann 4x löschen
  const seq = M.deleteSelectionSequence(buf, 40, { start: { x: 14, y: 0 }, end: { x: 18, y: 0 } }, false);
  assert.strictEqual(seq, L.repeat(4) + '\x7f'.repeat(4));
  // Markierung reicht über das Textende hinaus -> wird abgeschnitten
  const seq2 = M.deleteSelectionSequence(buf, 40, { start: { x: 18, y: 0 }, end: { x: 30, y: 0 } }, false);
  assert.strictEqual(seq2, '\x7f'.repeat(4));
  // Markierung im Prompt oder in der Ausgabe -> nicht anfassen
  assert.strictEqual(M.deleteSelectionSequence(buf, 40, { start: { x: 2, y: 0 }, end: { x: 14, y: 0 } }, false), null);
});

test('Markierung rechts vom Cursor löschen', () => {
  const buf = fakeBuffer([['mint@pc:~$ ls -la /etc']], 40, { x: 11, y: 0 });
  const seq = M.deleteSelectionSequence(buf, 40, { start: { x: 18, y: 0 }, end: { x: 22, y: 0 } }, false);
  assert.strictEqual(seq, R.repeat(11) + '\x7f'.repeat(4));
});
