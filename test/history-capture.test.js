'use strict';
const test = require('node:test');
const assert = require('node:assert');
const H = require('../src/renderer/history-capture');

test('erkennt Befehle hinter dem Linux-Mint-Prompt', () => {
  assert.strictEqual(H.extractCommand('matthias@mint-server:~$ ls -la'), 'ls -la');
  assert.strictEqual(H.extractCommand('matthias@mint-server:/var/log$ sudo tail -f syslog  '), 'sudo tail -f syslog');
  assert.strictEqual(H.extractCommand('root@mint:~# apt update'), 'apt update');
  assert.strictEqual(H.extractCommand('(venv) user@host:~/proj$ python app.py'), 'python app.py');
  assert.strictEqual(H.extractCommand('matthias@mint:~$ '), '');
});

test('ignoriert Zeilen ohne Prompt', () => {
  assert.strictEqual(H.extractCommand('Do you want to continue? [Y/n] y'), null);
  assert.strictEqual(H.extractCommand('total 48'), null);
  assert.strictEqual(H.extractCommand('[sudo] password for matthias: '), null);
});

test('erkennt Passwortabfragen', () => {
  assert.ok(H.looksLikePasswordPrompt('[sudo] password for matthias: '));
  assert.ok(H.looksLikePasswordPrompt('[sudo] Passwort für matthias: '));
  assert.ok(H.looksLikePasswordPrompt('Enter passphrase for key: '));
  assert.ok(!H.looksLikePasswordPrompt('matthias@mint:~$ '));
  // Mit Doppelpunkt im Text, PIN und Codes
  assert.ok(H.looksLikePasswordPrompt("Password for 'https://gg@github.com': "));
  assert.ok(H.looksLikePasswordPrompt('Password for user gg (db:5432): '));
  assert.ok(H.looksLikePasswordPrompt('Enter PIN for authenticator: '));
  assert.ok(H.looksLikePasswordPrompt('Verification code: '));
  // Befehle und normale Ausgaben sind keine Abfragen
  assert.ok(!H.looksLikePasswordPrompt('gg@mint:~$ grep password:'));
  assert.ok(!H.looksLikePasswordPrompt('Shipping address: '));
  assert.ok(!H.looksLikePasswordPrompt('Passwort wurde geändert.'));
});

test('liest umgebrochene Zeilen aus dem Buffer', () => {
  const lines = [
    { text: 'irrelevant', wrapped: false },
    { text: 'user@host:~$ echo aaaaaaaa', wrapped: false },
    { text: 'bbbb ccc', wrapped: true },
  ];
  const buffer = {
    baseY: 0,
    cursorY: 2,
    getLine: (y) => lines[y] && {
      isWrapped: lines[y].wrapped,
      translateToString: (trim) => (trim ? lines[y].text.trimEnd() : lines[y].text),
    },
  };
  assert.strictEqual(H.extractCommand(H.currentLine(buffer)), 'echo aaaaaaaabbbb ccc');
});

test('logicalLineAt liest Folgezeilen ab einer Startzeile', () => {
  const lines = [
    { text: 'user@host:~$ echo aaaaaaaa', wrapped: false },
    { text: 'bbbb ccc  ', wrapped: true },
    { text: 'ausgabe', wrapped: false },
  ];
  const buffer = {
    baseY: 0,
    cursorY: 1,
    getLine: (y) => lines[y] && { isWrapped: lines[y].wrapped, translateToString: () => lines[y].text },
  };
  assert.strictEqual(H.logicalLineStart(buffer), 0);
  assert.strictEqual(H.logicalLineAt(buffer, 0), 'user@host:~$ echo aaaaaaaabbbb ccc');
});
