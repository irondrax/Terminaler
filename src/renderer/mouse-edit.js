'use strict';

// Editor-ähnliche Mausbedienung in der Befehlszeile der Shell:
//  - Klick in den eingegebenen Befehl setzt den Cursor an diese Stelle
//  - markierten Text löschen (Entf/Rücktaste), ersetzen (tippen) oder ausschneiden (Strg+X)
//
// Ein Terminal kann den Cursor nicht selbst versetzen – das macht die Shell. Deshalb rechnen wir aus,
// wie viele Zeichen der Cursor nach links/rechts muss, und schicken entsprechend viele Pfeiltasten.
// Positionen werden als "Index" innerhalb der logischen Zeile gezählt: (Zeile - Startzeile) * Spalten + Spalte.

(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./history-capture'));
  else root.MouseEdit = factory(root.HistoryCapture);
})(typeof self !== 'undefined' ? self : this, function (HistoryCapture) {
  function lineStart(buffer, row) {
    let y = row;
    let line = buffer.getLine(y);
    while (line && line.isWrapped && y > 0) {
      y--;
      line = buffer.getLine(y);
    }
    return y;
  }

  function lineEnd(buffer, startRow) {
    let y = startRow;
    let next = buffer.getLine(y + 1);
    while (next && next.isWrapped) {
      y++;
      next = buffer.getLine(y + 1);
    }
    return y;
  }

  function cell(buffer, startRow, cols, idx) {
    const line = buffer.getLine(startRow + Math.floor(idx / cols));
    return line ? line.getCell(idx % cols) : undefined;
  }

  /** Anzahl Zeichen zwischen zwei Positionen (breite Zeichen wie Emojis zählen einmal). */
  function countChars(buffer, startRow, cols, from, to) {
    let n = 0;
    for (let i = Math.min(from, to); i < Math.max(from, to); i++) {
      const c = cell(buffer, startRow, cols, i);
      if (!c || c.getWidth() > 0) n++;
    }
    return n;
  }

  /**
   * Beschreibt die aktuelle Eingabezeile der Shell – oder null, wenn der Cursor nicht hinter einem Prompt steht.
   * @returns {{startRow:number, endRow:number, cursorIdx:number, cmdStart:number, editEnd:number} | null}
   */
  function inputInfo(buffer, cols) {
    if (buffer.type === 'alternate') return null;
    const cursorRow = buffer.baseY + buffer.cursorY;
    const startRow = lineStart(buffer, cursorRow);
    const endRow = Math.max(lineEnd(buffer, startRow), cursorRow);
    const text = HistoryCapture.logicalLineAt(buffer, startRow);
    const cmdStart = HistoryCapture.commandStart(text);
    if (cmdStart < 0) return null;
    const cursorIdx = (cursorRow - startRow) * cols + buffer.cursorX;
    if (cursorIdx < cmdStart) return null;

    // Ende des eingegebenen Textes (letztes nicht-leeres Zeichen)
    let lastText = cmdStart;
    const total = (endRow - startRow + 1) * cols;
    for (let i = cmdStart; i < total; i++) {
      const c = cell(buffer, startRow, cols, i);
      if (c && c.getChars() && c.getChars() !== ' ') lastText = i + 1;
    }
    return { startRow, endRow, cursorIdx, cmdStart, editEnd: Math.max(lastText, cursorIdx) };
  }

  function toIdx(info, cols, row, col) {
    return (row - info.startRow) * cols + col;
  }

  function arrows(n, appCursor) {
    if (!n) return '';
    const right = appCursor ? '\x1bOC' : '\x1b[C';
    const left = appCursor ? '\x1bOD' : '\x1b[D';
    return (n > 0 ? right : left).repeat(Math.abs(n));
  }

  /**
   * Tastenfolge, um den Cursor an die angeklickte Stelle zu setzen – oder null, wenn der Klick nicht in der
   * Eingabezeile liegt.
   */
  function clickSequence(buffer, cols, row, col, appCursor) {
    const info = inputInfo(buffer, cols);
    if (!info || row < info.startRow || row > info.endRow) return null;
    let target = toIdx(info, cols, row, col);
    target = Math.min(Math.max(target, info.cmdStart), info.editEnd);
    const n = countChars(buffer, info.startRow, cols, info.cursorIdx, target);
    return arrows(target >= info.cursorIdx ? n : -n, appCursor);
  }

  /**
   * Tastenfolge, um eine Markierung (0-basierte Spalten, Ende exklusiv) aus der Eingabezeile zu löschen –
   * oder null, wenn die Markierung nicht vollständig im eingegebenen Befehl liegt.
   */
  function deleteSelectionSequence(buffer, cols, selection, appCursor) {
    const info = inputInfo(buffer, cols);
    if (!info || !selection) return null;
    const a = toIdx(info, cols, selection.start.y, selection.start.x);
    const b = toIdx(info, cols, selection.end.y, selection.end.x);
    const from = Math.min(a, b);
    let to = Math.max(a, b);
    if (from < info.cmdStart || from >= info.editEnd) return null;
    to = Math.min(to, info.editEnd);
    const count = countChars(buffer, info.startRow, cols, from, to);
    if (count <= 0) return null;
    const move = countChars(buffer, info.startRow, cols, info.cursorIdx, to);
    return arrows(to >= info.cursorIdx ? move : -move, appCursor) + '\x7f'.repeat(count);
  }

  return { inputInfo, clickSequence, deleteSelectionSequence, countChars };
});
