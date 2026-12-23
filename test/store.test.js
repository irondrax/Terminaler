'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { Store, MAX_HISTORY } = require('../src/main/store');

const cipher = {
  available: () => true,
  encrypt: (s) => Buffer.from('enc:' + s).toString('base64'),
  decrypt: (s) => Buffer.from(s, 'base64').toString().replace(/^enc:/, ''),
};

function tmpStore() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'terminaler-'));
  return new Store(path.join(dir, 'data.json'), cipher);
}

test('Server speichern, Passwort verschlüsselt, Neuladen', () => {
  const s = tmpStore();
  const srv = s.saveServer({ host: '192.168.1.20', username: 'matthias', password: 'geheim', rememberPassword: true });
  assert.strictEqual(srv.name, '192.168.1.20');
  assert.strictEqual(srv.hasSavedPassword, true);
  assert.strictEqual(srv.secret, undefined, 'Geheimnis darf nicht an die Oberfläche gehen');
  const raw = fs.readFileSync(s.filePath, 'utf8');
  assert.ok(!raw.includes('geheim'), 'Passwort darf nicht im Klartext gespeichert sein');
  const s2 = new Store(s.filePath, cipher);
  assert.strictEqual(s2.getServerSecret(srv.id), 'geheim');

  // leer lassen = behalten
  s2.saveServer({ id: srv.id, host: '192.168.1.20', username: 'matthias', name: 'Mint' });
  assert.strictEqual(s2.getServerSecret(srv.id), 'geheim');
  // '' = löschen
  s2.saveServer({ id: srv.id, host: '192.168.1.20', username: 'matthias', password: '' });
  assert.strictEqual(s2.getServerSecret(srv.id), null);
});

test('Pflichtfelder werden geprüft', () => {
  const s = tmpStore();
  assert.throws(() => s.saveServer({ host: '', username: 'x' }), /Adresse/);
  assert.throws(() => s.saveServer({ host: 'x', username: '' }), /Benutzernamen/);
});

test('Verlauf: neueste zuerst, ohne Duplikate, mit Zähler und Favoriten', () => {
  const s = tmpStore();
  const id = s.saveServer({ host: 'h', username: 'u' }).id;
  s.addHistory(id, 'ls');
  s.addHistory(id, 'df -h');
  s.addHistory(id, 'ls');
  let h = s.getHistory(id);
  assert.deepStrictEqual(h.map((x) => x.cmd), ['ls', 'df -h']);
  assert.strictEqual(h[0].count, 2);
  s.togglePin(id, 'df -h');
  s.clearHistory(id);
  h = s.getHistory(id);
  assert.deepStrictEqual(h.map((x) => x.cmd), ['df -h']);
  for (let i = 0; i < MAX_HISTORY + 20; i++) s.addHistory(id, 'cmd ' + i);
  h = s.getHistory(id);
  assert.strictEqual(h.length, MAX_HISTORY);
  assert.ok(h.some((x) => x.cmd === 'df -h' && x.pinned), 'Favorit bleibt erhalten');
});

test('Bekannte Server und Einstellungen', () => {
  const s = tmpStore();
  s.setKnownHost('h', 22, 'SHA256:abc', 'ssh-ed25519');
  assert.strictEqual(s.getKnownHost('h', 22).fingerprint, 'SHA256:abc');
  assert.strictEqual(s.getKnownHost('h', 2222), null);
  const st = s.setSettings({ fontSize: 99, evil: true });
  assert.strictEqual(st.fontSize, 28);
  assert.strictEqual(st.evil, undefined);
});

test('Farbvarianten und Verlaufsbreite werden gespeichert', () => {
  const s = tmpStore();
  let st = s.setSettings({ appTheme: 'tag', terminalTheme: 'retro', historyWidth: 5000 });
  assert.strictEqual(st.appTheme, 'tag');
  assert.strictEqual(st.terminalTheme, 'retro');
  assert.strictEqual(st.historyWidth, 1200);
  st = s.setSettings({ historyWidth: 'abc', appTheme: 42 });
  assert.strictEqual(st.historyWidth, 300);
  assert.strictEqual(st.appTheme, 'nachtblau');
  const s2 = new Store(s.filePath, cipher);
  assert.strictEqual(s2.getSettings().terminalTheme, 'retro');
});

test('Alte Einstellungen (z. B. showCommandBar) werden beim Laden entfernt', () => {
  const s = tmpStore();
  fs.writeFileSync(s.filePath, JSON.stringify({ settings: { showCommandBar: true, fontSize: 18 } }));
  const s2 = new Store(s.filePath, cipher);
  assert.strictEqual(s2.getSettings().showCommandBar, undefined);
  assert.strictEqual(s2.getSettings().fontSize, 18);
});

test('Verzögertes Speichern bündelt Änderungen und blockiert nicht', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'terminaler-'));
  const file = path.join(dir, 'data.json');
  const s = new Store(file, cipher, { saveDelay: 30 });
  const id = s.saveServer({ host: 'h', username: 'u' }).id;
  for (let i = 0; i < 200; i++) s.addHistory(id, 'cmd ' + i);
  assert.ok(!fs.existsSync(file), 'noch nicht geschrieben (gebündelt)');
  await new Promise((r) => setTimeout(r, 150));
  const reloaded = new Store(file, cipher);
  assert.strictEqual(reloaded.getHistory(id).length, 200);

  // flushSync schreibt sofort (beim Beenden der App)
  s.addHistory(id, 'letzter Befehl');
  s.flushSync();
  assert.strictEqual(new Store(file, cipher).getHistory(id)[0].cmd, 'letzter Befehl');
});

test('Beschädigte Datendatei wird gesichert statt überschrieben', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'terminaler-'));
  const file = path.join(dir, 'data.json');
  fs.writeFileSync(file, '{ "servers": [ kaputt');
  const s = new Store(file, cipher);
  assert.deepStrictEqual(s.listServers(), []);
  const backups = fs.readdirSync(dir).filter((f) => f.startsWith('data.json.defekt-'));
  assert.strictEqual(backups.length, 1, 'Sicherungskopie angelegt');
  assert.strictEqual(fs.readFileSync(path.join(dir, backups[0]), 'utf8'), '{ "servers": [ kaputt');
});

/** Hintergrund-Schreiben künstlich verlangsamen, damit die Reihenfolge eindeutig ist. */
async function withSlowWrites(fn) {
  const original = fs.promises.writeFile;
  fs.promises.writeFile = async (...args) => {
    await new Promise((r) => setTimeout(r, 80));
    return original(...args);
  };
  try { await fn(); } finally { fs.promises.writeFile = original; }
}

test('Beenden während eines Hintergrund-Speicherns: nichts geht verloren', () => withSlowWrites(async () => {
  const file = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'terminaler-')), 'data.json');
  const s = new Store(file, cipher, { saveDelay: 1 });
  const id = s.saveServer({ host: 'h', username: 'u' }).id;
  await new Promise((r) => setTimeout(r, 30)); // Hintergrund-Vorgang läuft jetzt
  s.flushSync(); // App wird beendet, keine weiteren Änderungen
  assert.ok(fs.existsSync(file), 'muss sofort auf der Festplatte sein');
  assert.ok(new Store(file, cipher).getServer(id));
  await new Promise((r) => setTimeout(r, 150));
}));

test('Älterer Hintergrund-Vorgang überschreibt neuere Daten nicht', () => withSlowWrites(async () => {
  const file = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'terminaler-')), 'data.json');
  const s = new Store(file, cipher, { saveDelay: 1 });
  const id = s.saveServer({ host: 'h', username: 'u' }).id;
  s.addHistory(id, 'alt');
  await new Promise((r) => setTimeout(r, 30));
  s.addHistory(id, 'neu');
  s.flushSync();
  await new Promise((r) => setTimeout(r, 200));
  assert.strictEqual(new Store(file, cipher).getHistory(id)[0].cmd, 'neu');
}));
