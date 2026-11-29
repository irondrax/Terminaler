'use strict';
const test = require('node:test');
const assert = require('node:assert');
const T = require('../src/renderer/themes');

const HEX = /^#[0-9a-f]{6}([0-9a-f]{2})?$/i;
const contrast = (a, b) => {
  const [l1, l2] = [T.luminance(a), T.luminance(b)].sort((x, y) => y - x);
  return (l1 + 0.05) / (l2 + 0.05);
};

test('wenige, vollständige Designs', () => {
  assert.strictEqual(T.APP_THEMES.length, 4);
  assert.strictEqual(T.TERMINAL_THEMES.length, 5);
  const appKeys = Object.keys(T.APP_THEMES[0].vars).filter((k) => k !== 'shadow');
  const termKeys = Object.keys(T.APP_THEMES[0].terminal);
  for (const t of T.APP_THEMES) {
    for (const k of appKeys) assert.match(t.vars[k], HEX, `${t.id}.${k}`);
    for (const k of termKeys) assert.match(t.terminal[k], HEX, `${t.id}.terminal.${k}`);
  }
  for (const t of T.TERMINAL_THEMES.filter((x) => x.theme)) {
    for (const k of termKeys) assert.match(t.theme[k], HEX, `${t.id}.${k}`);
  }
});

test('AMOLED nutzt reines Schwarz', () => {
  assert.strictEqual(T.appTheme('amoled').vars.bg, '#000000');
  assert.strictEqual(T.resolveTerminal('amoled', 'auto').background, '#000000');
  assert.strictEqual(T.resolveTerminal('nachtblau', 'amoled').background, '#000000');
});

test('unbekannte (alte) Design-Namen fallen auf den Standard zurück', () => {
  assert.strictEqual(T.appTheme('mitternacht').id, 'nachtblau');
  assert.strictEqual(T.terminalTheme('standard').id, 'auto');
  // "Passend zum Design" nimmt die Terminal-Farben des App-Designs
  assert.strictEqual(T.resolveTerminal('tag', 'auto'), T.appTheme('tag').terminal);
  assert.strictEqual(T.resolveTerminal('tag', 'klassisch').background, '#0c0c0c');
});

test('Text ist in jedem Design gut lesbar', () => {
  const terminals = T.APP_THEMES.map((t) => [t.id, t.terminal])
    .concat(T.TERMINAL_THEMES.filter((t) => t.theme).map((t) => [t.id, t.theme]));
  for (const t of T.APP_THEMES) {
    assert.ok(contrast(t.vars.text, t.vars.bg) > 7, t.id);
    assert.ok(contrast(t.vars['text-muted'], t.vars.bg) > 4.5, t.id + ' muted');
  }
  for (const [id, c] of terminals) {
    assert.ok(contrast(c.foreground, c.background) > 4.5, id);
    // Prompt unter Linux Mint: grün (Benutzer) und blau (Ordner)
    assert.ok(contrast(c.brightGreen, c.background) > 3, id + ' grün');
    assert.ok(contrast(c.brightBlue, c.background) > 3, id + ' blau');
  }
});
