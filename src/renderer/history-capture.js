'use strict';

// Hilfsfunktionen, um aus der aktuellen Terminalzeile den eingegebenen Befehl herauszulesen.
// Passwörter werden vom Server nicht angezeigt (kein Echo) und landen deshalb nie im Verlauf.

(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.HistoryCapture = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  // Typischer Prompt unter Linux Mint/Ubuntu:  benutzer@rechner:~/ordner$ befehl
  // Optional mit Präfix wie "(venv) " oder "(base) ". Root endet mit "#".
  const PROMPT_RE = /^(?:\([^)]*\)\s*)*[\w.\-]+@[\w.\-]+(?::[^$#]*)?[$#] ?(.*)$/;
  // Einfache Prompts wie "bash-5.1$ " oder "[user@host dir]$ "
  const ALT_PROMPT_RE = /^(?:\[[^\]]+\]|bash-[\d.]+|sh-[\d.]+)[$#] ?(.*)$/;
  // Auch mit Doppelpunkt im Text, z. B.  Password for 'https://name@github.com':  sowie PIN- und Code-Abfragen.
  const PASSWORD_RE = /(passwor[dt]|passphrase|kennwort|\[sudo\]|\bpin\b|\btoken\b|(verification|one-time|security) code|bestätigungscode).*:\s*$/i;

  /** Liefert den Befehl hinter dem Prompt oder null, wenn die Zeile kein Shell-Prompt ist. */
  function extractCommand(line) {
    if (typeof line !== 'string') return null;
    const text = line.replace(/\s+$/, '');
    let m = text.match(PROMPT_RE) || text.match(ALT_PROMPT_RE);
    if (!m) return null;
    return m[1].trim();
  }

  /** Spalte, an der der eingegebene Befehl hinter dem Prompt beginnt (-1 = kein Prompt erkannt). */
  function commandStart(line) {
    if (typeof line !== 'string') return -1;
    const text = line.replace(/\s+$/, '');
    const m = text.match(PROMPT_RE) || text.match(ALT_PROMPT_RE);
    if (!m) return -1;
    if (m[1] === '') return /[$#]$/.test(text) ? text.length + 1 : text.length; // "user@pc:~$ " ohne Befehl
    return text.length - m[1].length;
  }

  function looksLikePrompt(line) {
    return extractCommand(line) !== null;
  }

  function looksLikePasswordPrompt(line) {
    // Ein Befehl hinter dem Shell-Prompt (z. B. "grep password:") ist keine Abfrage.
    if (looksLikePrompt(line)) return false;
    return PASSWORD_RE.test(String(line || '').replace(/\s+$/, ' '));
  }

  /**
   * Liest die logische Zeile (inkl. umgebrochener Zeilen) an der Cursorposition aus einem xterm-Buffer.
   */
  function currentLine(buffer) {
    let y = buffer.baseY + buffer.cursorY;
    let line = buffer.getLine(y);
    if (!line) return '';
    let text = line.translateToString(true);
    while (line && line.isWrapped && y > 0) {
      y--;
      line = buffer.getLine(y);
      if (!line) break;
      text = line.translateToString(false) + text;
    }
    return text;
  }

  /** Erste Bildschirmzeile der logischen Zeile, in der der Cursor steht. */
  function logicalLineStart(buffer) {
    let y = buffer.baseY + buffer.cursorY;
    let line = buffer.getLine(y);
    while (line && line.isWrapped && y > 0) {
      y--;
      line = buffer.getLine(y);
    }
    return y;
  }

  /** Text der logischen Zeile ab Bildschirmzeile y (inkl. Folgezeilen, die umgebrochen wurden). */
  function logicalLineAt(buffer, y) {
    let line = buffer.getLine(y);
    if (!line) return '';
    let text = line.translateToString(false);
    let next = buffer.getLine(y + 1);
    while (next && next.isWrapped) {
      text += next.translateToString(false);
      y++;
      next = buffer.getLine(y + 1);
    }
    return text.replace(/\s+$/, '');
  }

  return { extractCommand, commandStart, looksLikePrompt, looksLikePasswordPrompt, currentLine, logicalLineStart, logicalLineAt };
});
