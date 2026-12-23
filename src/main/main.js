'use strict';

const path = require('path');
const fs = require('fs');
const { app, BrowserWindow, ipcMain, dialog, shell, clipboard, safeStorage, Menu, nativeTheme } = require('electron');

const { Store } = require('./store');
// SSH-Bibliothek und Netzwerksuche erst laden, wenn sie gebraucht werden (schnellerer Start)
const lazy = (load) => { let m; return () => (m || (m = load())); };
const sshModule = lazy(() => require('./ssh'));
const sshUtils = lazy(() => require('ssh2').utils);
const scannerModule = lazy(() => require('./scanner'));
const desktopModule = lazy(() => require('./desktop'));

// Ausgabe-Steuerung: Daten gebündelt an die Oberfläche schicken und den Server bremsen,
// wenn die Anzeige mehr als HIGH_WATER Bytes im Rückstand ist.
const HIGH_WATER = 1024 * 1024;
const LOW_WATER = 256 * 1024;
const MAX_CHUNK = 256 * 1024;
const updater = require('./updater');
const Themes = require('../renderer/themes');

app.setAppUserModelId('de.irondrax.terminaler');
nativeTheme.themeSource = 'dark';

const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
}

let win = null;
let store = null;
let session = null; // aktuelle SSH-Sitzung
let connecting = null; // Sitzung, die gerade aufgebaut wird
let flow = null; // Gegendruck-Zustand der aktuellen Sitzung
let desktopStream = null; // Verbindung zum grafischen Desktop
let desktopSeq = 0;
let sessionSeq = 0;
let allowQuit = false;
const pendingHostKeys = new Map();

function send(channel, payload) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, payload);
}

function createWindow() {
  const appTheme = Themes.appTheme(store.getSettings().appTheme);
  nativeTheme.themeSource = appTheme.dark ? 'dark' : 'light';
  win = new BrowserWindow({
    width: 1180,
    height: 760,
    minWidth: 760,
    minHeight: 500,
    title: 'Terminaler',
    backgroundColor: appTheme.vars.bg,
    icon: path.join(__dirname, '..', 'renderer', 'assets', 'icon.png'),
    titleBarStyle: 'hidden',
    titleBarOverlay: {
      color: appTheme.vars.bg,
      symbolColor: appTheme.vars['text-muted'],
      height: 44,
    },
    show: false,
    webPreferences: {
      preload: path.join(__dirname, '..', 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false,
      // Auch minimiert alle Ausgaben sofort verarbeiten. Sonst drosselt Chromium die Oberfläche
      // im Hintergrund, und über den Gegendruck würde z. B. ein laufendes "apt upgrade" ausgebremst.
      backgroundThrottling: false,
    },
  });

  win.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
  win.once('ready-to-show', () => win.show());

  // Links (z. B. im Terminal) im normalen Browser öffnen, nie im App-Fenster.
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e) => e.preventDefault());

  win.on('close', (e) => {
    if (allowQuit || !session) return;
    const choice = dialog.showMessageBoxSync(win, {
      type: 'question',
      buttons: ['Beenden', 'Abbrechen'],
      defaultId: 1,
      cancelId: 1,
      title: 'Terminaler beenden?',
      message: 'Du bist noch mit einem Server verbunden.',
      detail: 'Beim Beenden wird die Verbindung getrennt. Laufende Befehle auf dem Server können dabei abbrechen.',
    });
    if (choice !== 0) e.preventDefault();
  });

  win.on('closed', () => {
    win = null;
    stopAllSessions();
  });
}

app.on('second-instance', () => {
  if (win) {
    if (win.isMinimized()) win.restore();
    win.focus();
  }
});

app.whenReady().then(() => {
  if (!gotSingleInstanceLock) return; // Terminaler läuft schon – das vorhandene Fenster wird nach vorne geholt
  Menu.setApplicationMenu(null);

  store = new Store(path.join(app.getPath('userData'), 'terminaler-data.json'), {
    available: () => safeStorage.isEncryptionAvailable(),
    encrypt: (s) => safeStorage.encryptString(s).toString('base64'),
    decrypt: (s) => safeStorage.decryptString(Buffer.from(s, 'base64')),
  }, { saveDelay: 400 });

  updater.init((status) => send('update:status', status));
  registerIpc();
  createWindow();

  if (store.getSettings().autoUpdate) {
    setTimeout(() => updater.check(), 4000);
  }
});

app.on('window-all-closed', () => app.quit());
app.on('will-quit', () => {
  if (store) store.flushSync(); // noch nicht gespeicherte Änderungen sicher schreiben
});

// ---------------------------------------------------------------------------

function registerIpc() {
  // --- App ---
  ipcMain.handle('app:set-theme', (_e, { dark, color, symbolColor } = {}) => {
    nativeTheme.themeSource = dark === false ? 'light' : 'dark';
    if (!win || win.isDestroyed()) return;
    const isColor = (c) => typeof c === 'string' && /^#[0-9a-f]{6}$/i.test(c);
    if (isColor(color)) win.setBackgroundColor(color);
    try {
      if (isColor(color) && isColor(symbolColor)) win.setTitleBarOverlay({ color, symbolColor, height: 44 });
    } catch (_) { /* nicht auf jedem System verfügbar */ }
  });

  ipcMain.handle('app:info', () => ({
    version: app.getVersion(),
    packaged: app.isPackaged,
    canEncrypt: safeStorage.isEncryptionAvailable(),
    e2e: process.env.TERMINALER_E2E === '1', // nur für automatische Tests
    // Grafikkarte nutzbar? Dann zeichnet das Terminal per WebGL (deutlich schneller bei viel Ausgabe).
    gpu: (() => {
      const forced = process.env.TERMINALER_RENDERER;
      if (forced === 'webgl' || forced === 'dom') return forced === 'webgl';
      try {
        const st = app.getGPUFeatureStatus();
        return st.webgl2 === 'enabled' || st.webgl === 'enabled';
      } catch (_) {
        return false;
      }
    })(),
  }));

  // --- Server ---
  ipcMain.handle('servers:list', () => store.listServers());
  ipcMain.handle('servers:save', (_e, input) => wrap(() => store.saveServer(input)));
  ipcMain.handle('servers:delete', (_e, id) => wrap(() => store.deleteServer(id)));
  ipcMain.handle('servers:forget-password', (_e, id) => wrap(() => store.setServerSecret(id, null)));

  ipcMain.handle('dialog:pick-key', async () => {
    const r = await dialog.showOpenDialog(win, {
      title: 'SSH-Schlüsseldatei auswählen',
      properties: ['openFile', 'showHiddenFiles'],
      defaultPath: path.join(app.getPath('home'), '.ssh'),
    });
    return r.canceled ? null : r.filePaths[0];
  });

  // --- Netzwerksuche ---
  ipcMain.handle('scan:start', async () => {
    try {
      const results = await scannerModule().scanNetwork({
        onProgress: (done, total) => send('scan:progress', { done, total }),
      });
      return { ok: true, results };
    } catch (err) {
      return { ok: false, error: String(err.message || err) };
    }
  });

  // --- SSH ---
  ipcMain.handle('ssh:connect', (_e, args) => connect(args));
  ipcMain.on('ssh:write', (_e, data) => {
    if (session && typeof data === 'string') session.write(data);
  });
  ipcMain.on('ssh:ack', (_e, bytes) => {
    if (!flow || typeof bytes !== 'number') return;
    flow.unacked = Math.max(0, flow.unacked - bytes);
    if (flow.paused && flow.unacked < LOW_WATER) {
      flow.paused = false;
      if (session) session.resume();
    }
  });
  ipcMain.on('ssh:resize', (_e, { cols, rows }) => {
    if (session) session.resize(cols, rows);
  });
  ipcMain.handle('ssh:disconnect', () => stopAllSessions());
  ipcMain.handle('ssh:hostkey-answer', (_e, { id, trust }) => {
    const p = pendingHostKeys.get(id);
    if (p) {
      pendingHostKeys.delete(id);
      p(!!trust);
    }
  });

  // --- Grafischer Desktop ---
  ipcMain.handle('desktop:open', (_e, size) => openDesktop(size || {}));
  ipcMain.on('desktop:rescale', (_e, { width, height, ratio } = {}) => {
    if (session && desktopStream) desktopModule().rescaleDesktop(session, width, height, ratio).catch(() => {});
  });
  ipcMain.on('desktop:attach', () => {
    const stream = desktopStream;
    if (!stream) return;
    stream.on('data', (d) => { if (stream === desktopStream) send('desktop:data', d); });
  });
  ipcMain.on('desktop:write', (_e, data) => {
    if (desktopStream && data instanceof Uint8Array) desktopStream.write(Buffer.from(data.buffer, data.byteOffset, data.byteLength));
  });
  ipcMain.on('desktop:close', () => closeDesktop());

  // --- Verlauf ---
  ipcMain.handle('history:get', (_e, serverId) => store.getHistory(serverId));
  ipcMain.handle('history:add', (_e, { serverId, cmd }) => store.addHistory(serverId, cmd));
  ipcMain.handle('history:remove', (_e, { serverId, cmd }) => store.removeHistory(serverId, cmd));
  ipcMain.handle('history:pin', (_e, { serverId, cmd }) => store.togglePin(serverId, cmd));
  ipcMain.handle('history:clear', (_e, serverId) => store.clearHistory(serverId || null));

  // --- Einstellungen ---
  ipcMain.handle('settings:get', () => store.getSettings());
  ipcMain.handle('settings:set', (_e, partial) => store.setSettings(partial));

  // --- Zwischenablage ---
  ipcMain.handle('clipboard:read', () => clipboard.readText());
  ipcMain.handle('clipboard:write', (_e, text) => clipboard.writeText(String(text || '')));

  // --- Updates ---
  ipcMain.handle('update:check', () => updater.check());
  ipcMain.handle('update:download', () => updater.download());
  ipcMain.handle('update:install', () => {
    allowQuit = true;
    stopAllSessions();
    updater.install();
  });
  ipcMain.handle('update:status', () => updater.status());
}

function wrap(fn) {
  try {
    return { ok: true, value: fn() };
  } catch (err) {
    return { ok: false, error: String(err.message || err) };
  }
}

/**
 * Baut eine Verbindung auf.
 * args: { serverId, password?, rememberPassword?, passphrase?, cols, rows }
 * Rückgabe: { ok:true } | { ok:false, needPassword?, needPassphrase?, error:{title, detail} }
 */
async function connect(args) {
  const server = store.getServer(args.serverId);
  if (!server) return { ok: false, error: { title: 'Server nicht gefunden', detail: '' } };

  stopAllSessions();
  const mySeq = sessionSeq;

  const opts = {
    host: server.host,
    port: server.port || 22,
    username: server.username,
    cols: args.cols,
    rows: args.rows,
  };

  let usedSavedPassword = false;
  if (server.authType === 'key') {
    let keyData;
    try {
      keyData = fs.readFileSync(server.keyPath);
    } catch (_) {
      return { ok: false, error: { title: 'Schlüsseldatei nicht gefunden', detail: server.keyPath } };
    }
    const parsed = sshUtils().parseKey(keyData, args.passphrase || undefined);
    if (parsed instanceof Error) {
      if (/passphrase/i.test(parsed.message)) {
        return {
          ok: false,
          needPassphrase: true,
          error: args.passphrase ? { title: 'Falsches Schlüssel-Passwort', detail: '' } : null,
        };
      }
      return { ok: false, error: { title: 'Schlüsseldatei ungültig', detail: parsed.message } };
    }
    opts.privateKey = keyData;
    if (args.passphrase) opts.passphrase = args.passphrase;
  } else {
    let password = args.password;
    if (!password) {
      password = store.getServerSecret(server.id);
      usedSavedPassword = !!password;
    }
    if (!password) return { ok: false, needPassword: true, error: null };
    opts.password = password;
  }

  if (mySeq !== sessionSeq) return { ok: false, aborted: true };
  const { SshSession, friendlyError } = sshModule();

  // Mehrere kleine Datenpakete, die kurz hintereinander kommen, als ein Paket weitergeben.
  const myFlow = { unacked: 0, paused: false };
  let chunks = [];
  let size = 0;
  let scheduled = false;
  const flush = () => {
    scheduled = false;
    if (!size) return;
    const data = chunks.length === 1 ? chunks[0] : Buffer.concat(chunks, size);
    chunks = [];
    size = 0;
    if (mySeq !== sessionSeq) return;
    send('ssh:data', data);
    myFlow.unacked += data.length;
    if (!myFlow.paused && myFlow.unacked > HIGH_WATER) {
      myFlow.paused = true;
      s.pause();
    }
  };

  const s = new SshSession({
    verifyHostKey: ({ fingerprint, keyType }) => verifyHostKey(server, fingerprint, keyType),
    onData: (buf) => {
      chunks.push(buf);
      size += buf.length;
      if (size >= MAX_CHUNK) flush();
      else if (!scheduled) {
        scheduled = true;
        setImmediate(flush);
      }
    },
    onClose: (reason) => {
      if (mySeq === sessionSeq) {
        session = null;
        send('ssh:closed', reason);
      }
    },
  });

  connecting = s;
  flow = myFlow;
  try {
    await s.connect(opts);
  } catch (err) {
    if (connecting === s) connecting = null;
    if (mySeq !== sessionSeq) return { ok: false, aborted: true };
    const friendly = err.friendly || friendlyError(err, opts);
    const authFailed = friendly.title === 'Anmeldung fehlgeschlagen';
    if (authFailed && usedSavedPassword) {
      // Gespeichertes Passwort stimmt nicht mehr -> neu abfragen.
      return { ok: false, needPassword: true, error: { title: 'Gespeichertes Passwort stimmt nicht mehr', detail: 'Bitte gib dein aktuelles Passwort ein.' } };
    }
    if (authFailed && server.authType === 'key') {
      return {
        ok: false,
        error: {
          title: 'Schlüssel wurde abgelehnt',
          detail: 'Der Server kennt diesen Schlüssel nicht. Prüfe Benutzername und Schlüsseldatei, '
            + 'oder hinterlege den öffentlichen Schlüssel auf dem Server in ~/.ssh/authorized_keys.',
        },
      };
    }
    return { ok: false, needPassword: authFailed, error: friendly };
  }

  if (connecting === s) connecting = null;
  if (mySeq !== sessionSeq) {
    s.disconnect();
    return { ok: false, aborted: true };
  }

  session = s;
  if (server.authType !== 'key' && args.password && args.rememberPassword) {
    store.setServerSecret(server.id, args.password);
  }
  store.touchServer(server.id);
  return { ok: true };
}

/** Öffnet den Desktop des Servers. Die Daten fließen erst nach 'desktop:attach', damit nichts verloren geht. */
async function openDesktop({ width, height, ratio }) {
  closeDesktop();
  const mine = desktopSeq;
  const s = session;
  if (!s) return { status: 'failed', detail: 'Du bist nicht mit dem Server verbunden.' };
  let result;
  try {
    result = await desktopModule().openDesktop(s, width, height, ratio);
  } catch (err) {
    result = { status: 'failed', detail: String(err.message || err) };
  }
  const { stream, ...info } = result;
  if (mine !== desktopSeq || s !== session) {
    if (stream) stream.destroy();
    return { status: 'aborted', detail: '' };
  }
  if (stream) {
    desktopStream = stream;
    stream.on('error', () => {});
    // 'end' reicht: Beendet sich der Desktop, schließt der Server nur seine Hälfte der Verbindung.
    const ended = () => {
      if (stream !== desktopStream) return;
      closeDesktop();
      send('desktop:closed');
    };
    stream.on('end', ended);
    stream.on('close', ended);
  }
  return info;
}

/** Trennt nur die Anzeige; der Desktop läuft auf dem Server weiter. */
function closeDesktop() {
  desktopSeq++;
  const stream = desktopStream;
  desktopStream = null;
  if (stream) stream.destroy();
}

/** Beendet laufende und gerade entstehende Verbindungen (ohne "getrennt"-Meldung an die Oberfläche). */
function stopAllSessions() {
  sessionSeq++;
  for (const resolve of pendingHostKeys.values()) resolve(false);
  pendingHostKeys.clear();
  closeDesktop();
  if (connecting) connecting.disconnect();
  if (session) session.disconnect();
  connecting = null;
  session = null;
  flow = null;
}

function verifyHostKey(server, fingerprint, keyType) {
  const port = server.port || 22;
  const known = store.getKnownHost(server.host, port);
  if (known && known.fingerprint === fingerprint) return Promise.resolve(true);

  const id = `${Date.now()}-${Math.random().toString(36).slice(2)}`;
  return new Promise((resolve) => {
    pendingHostKeys.set(id, (trust) => {
      if (trust) store.setKnownHost(server.host, port, fingerprint, keyType);
      resolve(trust);
    });
    send('ssh:hostkey', {
      id,
      host: server.host,
      port,
      serverName: server.name,
      fingerprint,
      keyType,
      changed: !!known,
      previous: known ? known.fingerprint : null,
    });
  });
}
