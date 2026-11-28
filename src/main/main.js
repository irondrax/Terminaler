'use strict';

const path = require('path');
const fs = require('fs');
const { app, BrowserWindow, ipcMain, dialog, shell, clipboard, safeStorage, Menu, nativeTheme } = require('electron');
const { utils: sshUtils } = require('ssh2');

const { Store } = require('./store');
const { SshSession, friendlyError } = require('./ssh');
const { scanNetwork } = require('./scanner');
const updater = require('./updater');
const Themes = require('../renderer/themes');

app.setAppUserModelId('de.irondrax.terminaler');
nativeTheme.themeSource = 'dark';

if (!app.requestSingleInstanceLock()) {
  app.quit();
}

let win = null;
let store = null;
let session = null; // aktuelle SSH-Sitzung
let connecting = null; // Sitzung, die gerade aufgebaut wird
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
  Menu.setApplicationMenu(null);

  store = new Store(path.join(app.getPath('userData'), 'terminaler-data.json'), {
    available: () => safeStorage.isEncryptionAvailable(),
    encrypt: (s) => safeStorage.encryptString(s).toString('base64'),
    decrypt: (s) => safeStorage.decryptString(Buffer.from(s, 'base64')),
  });

  updater.init((status) => send('update:status', status));
  registerIpc();
  createWindow();

  if (store.getSettings().autoUpdate) {
    setTimeout(() => updater.check(), 4000);
  }
});

app.on('window-all-closed', () => app.quit());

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
      const results = await scanNetwork({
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
    const parsed = sshUtils.parseKey(keyData, args.passphrase || undefined);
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
  const s = new SshSession({
    verifyHostKey: ({ fingerprint, keyType }) => verifyHostKey(server, fingerprint, keyType),
    onData: (buf) => {
      if (mySeq === sessionSeq) send('ssh:data', buf);
    },
    onClose: (reason) => {
      if (mySeq === sessionSeq) {
        session = null;
        send('ssh:closed', reason);
      }
    },
  });

  connecting = s;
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
    return { ok: false, needPassword: authFailed && server.authType !== 'key', error: friendly };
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

/** Beendet laufende und gerade entstehende Verbindungen (ohne "getrennt"-Meldung an die Oberfläche). */
function stopAllSessions() {
  sessionSeq++;
  for (const resolve of pendingHostKeys.values()) resolve(false);
  pendingHostKeys.clear();
  if (connecting) connecting.disconnect();
  if (session) session.disconnect();
  connecting = null;
  session = null;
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
