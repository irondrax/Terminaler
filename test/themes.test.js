'use strict';
const test = require('node:test');
const assert = require('node:assert');
const T = require('../src/renderer/themes');

test('alle Farbvarianten sind vollständig', () => {
  const appKeys = Object.keys(T.APP_THEMES[0].vars).filter((k) => k !== 'shadow');
  const ids = new Set();
  for (const t of T.APP_THEMES) {
    assert.ok(!ids.has(t.id)); ids.add(t.id);
    for (const k of appKeys) assert.match(t.vars[k], /^#[0-9a-f]{6}([0-9a-f]{2})?$/i, `${t.id}.${k}`);
  }
  const termKeys = Object.keys(T.TERMINAL_THEMES[0].theme);
  for (const t of T.TERMINAL_THEMES) {
    for (const k of termKeys) assert.match(t.theme[k], /^#[0-9a-f]{6}([0-9a-f]{2})?$/i, `${t.id}.${k}`);
  }
  assert.strictEqual(T.appTheme('gibtsnicht').id, 'mitternacht');
  assert.strictEqual(T.terminalTheme('gibtsnicht').id, 'standard');
});

test('Text ist in jedem Design gut lesbar', () => {
  const contrast = (a, b) => {
    const [l1, l2] = [T.luminance(a), T.luminance(b)].sort((x, y) => y - x);
    return (l1 + 0.05) / (l2 + 0.05);
  };
  for (const t of T.APP_THEMES) assert.ok(contrast(t.vars.text, t.vars.bg) > 7, t.id);
  for (const t of T.TERMINAL_THEMES) {
    assert.ok(contrast(t.theme.foreground, t.theme.background) > 4.5, t.id);
    // Prompt unter Linux Mint: grün (Benutzer) und blau (Ordner)
    assert.ok(contrast(t.theme.brightGreen, t.theme.background) > 3, t.id + ' grün');
    assert.ok(contrast(t.theme.brightBlue, t.theme.background) > 3, t.id + ' blau');
  }
});
