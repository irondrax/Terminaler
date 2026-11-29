'use strict';
// Die Android-App (android/…/Themes.kt) verwendet dieselben Farbdesigns wie die Desktop-Version.
// Dieser Test stellt sicher, dass beide nicht auseinanderlaufen.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const { APP_THEMES, TERMINAL_THEMES } = require('../src/renderer/themes');

const KOTLIN = fs.readFileSync(
  path.join(__dirname, '../android/app/src/main/java/de/irondrax/terminaler/mobile/ui/theme/Themes.kt'),
  'utf8',
);

// App-Designs und Terminal-Farben können dieselbe ID haben (z. B. "amoled"): getrennt suchen.
const TERMINAL_START = KOTLIN.indexOf('val terminal: List<');

/** Text des Kotlin-Blocks für ein Design (von `id = "…"` bis zum nächsten `id = "`). */
function block(id, from = 0) {
  const start = KOTLIN.indexOf(`id = "${id}"`, from);
  assert.ok(start >= 0, `Design "${id}" fehlt in Themes.kt`);
  const next = KOTLIN.indexOf('id = "', start + 5);
  return KOTLIN.slice(start, next < 0 ? undefined : next);
}

const camel = (k) => k.replace(/-([a-z0-9])/g, (_, c) => c.toUpperCase());

function expectColor(text, name, value, where) {
  const m = text.match(new RegExp(`\\b${name} = hex\\("(#[0-9a-fA-F]+)"\\)`));
  assert.ok(m, `${where}: ${name} fehlt in Themes.kt`);
  assert.strictEqual(m[1].toLowerCase(), value.toLowerCase(), `${where}: ${name}`);
}

test('App-Designs stimmen mit der Android-App überein', () => {
  for (const theme of APP_THEMES) {
    const b = block(theme.id).split('val terminal: List<')[0];
    assert.ok(b.includes(`name = "${theme.name}"`), `${theme.id}: Name`);
    assert.ok(b.includes(`dark = ${theme.dark}`), `${theme.id}: dark`);
    for (const [key, value] of Object.entries(theme.vars)) {
      if (key === 'shadow' || key === 'backdrop') continue; // nur Desktop
      expectColor(b, camel(key), value, theme.id);
    }
    for (const key of ['background', 'foreground', 'cursor', 'red', 'green', 'yellow', 'blue', 'magenta', 'cyan']) {
      expectColor(b, key, theme.terminal[key], `${theme.id}/terminal`);
    }
  }
});

test('Terminal-Farben stimmen mit der Android-App überein', () => {
  for (const t of TERMINAL_THEMES) {
    const b = block(t.id, TERMINAL_START);
    assert.ok(b.includes(`name = "${t.name}"`), `${t.id}: Name`);
    if (!t.theme) continue;
    for (const key of ['background', 'foreground', 'cursor', 'red', 'green', 'yellow', 'blue', 'magenta', 'cyan']) {
      expectColor(b, key, t.theme[key], t.id);
    }
  }
});
