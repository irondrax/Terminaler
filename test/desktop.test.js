'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');
const { parseResult, normalizeSize, normalizeScale, openDesktop } = require('../src/main/desktop');

test('Fenstergröße wird auf sinnvolle ganze Zahlen begrenzt', () => {
  assert.strictEqual(normalizeSize(1158.4, 694.6), '1158x695');
  assert.strictEqual(normalizeSize(10, 99999), '640x4320');
  assert.strictEqual(normalizeSize('1; rm x', undefined), '1280x800');
});

test('Anzeige-Vergrößerung wird als Prozentwert übergeben', () => {
  assert.strictEqual(normalizeScale(1.25), 125);
  assert.strictEqual(normalizeScale(1.5), 150);
  assert.strictEqual(normalizeScale(0.8), 100);
  assert.strictEqual(normalizeScale('x; reboot'), 100);
});

test('Ergebnis des Startskripts wird sicher gelesen', () => {
  assert.deepStrictEqual(parseResult('Willkommen!\nTERMINALER started /home/a b/.terminaler/desktop.sock\n'),
    { status: 'started', detail: '/home/a b/.terminaler/desktop.sock' });
  assert.strictEqual(parseResult('TERMINALER missing-vnc \n').status, 'missing-vnc');
  assert.strictEqual(parseResult('').status, 'failed');
  assert.strictEqual(parseResult('TERMINALER ready').status, 'failed');
  assert.strictEqual(parseResult('TERMINALER quatsch /x').status, 'failed');
});

test('Desktop wird nur bei Erfolg verbunden', async () => {
  const calls = [];
  const fake = (out) => ({
    run: async (cmd, script) => { calls.push(cmd); assert.match(script, /Xtigervnc/); return out; },
    openSocket: async (p) => ({ pfad: p }),
  });
  assert.deepStrictEqual((await openDesktop(fake('TERMINALER ready /s\n'), 800, 600, 1.5)).stream, { pfad: '/s' });
  assert.strictEqual(calls[0], 'sh -s start 800x600 150');
  assert.strictEqual((await openDesktop(fake('TERMINALER missing-vnc \n'), 800, 600)).stream, undefined);
});

test('Startskript ist gültig und hat Unix-Zeilenenden', { skip: process.platform === 'win32' && 'braucht sh' }, () => {
  const file = path.join(__dirname, '..', 'src', 'main', 'desktop-start.sh');
  assert.ok(!fs.readFileSync(file, 'utf8').includes('\r'));
  assert.strictEqual(spawnSync('sh', ['-n', file]).status, 0);
});
