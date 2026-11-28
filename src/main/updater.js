'use strict';

// Update-Funktion: lädt neue Versionen aus den GitHub-Releases von irondrax/Terminaler.

const { app } = require('electron');

let autoUpdater = null;
let send = () => {};
let lastStatus = { state: 'idle' };

function setStatus(status) {
  lastStatus = status;
  send(status);
}

function init(sendFn) {
  send = sendFn;
  if (!app.isPackaged) return; // in der Entwicklungsversion gibt es keine Updates

  ({ autoUpdater } = require('electron-updater'));
  autoUpdater.autoDownload = false;
  autoUpdater.autoInstallOnAppQuit = true;
  autoUpdater.allowPrerelease = false;

  autoUpdater.on('checking-for-update', () => setStatus({ state: 'checking' }));
  autoUpdater.on('update-available', (info) => setStatus({
    state: 'available',
    version: info.version,
    notes: typeof info.releaseNotes === 'string' ? stripHtml(info.releaseNotes) : '',
  }));
  autoUpdater.on('update-not-available', () => setStatus({ state: 'none', version: app.getVersion() }));
  autoUpdater.on('download-progress', (p) => setStatus({
    state: 'downloading',
    percent: Math.round(p.percent || 0),
    version: lastStatus.version,
  }));
  autoUpdater.on('update-downloaded', (info) => setStatus({ state: 'downloaded', version: info.version }));
  autoUpdater.on('error', (err) => setStatus({
    state: 'error',
    message: friendly(err),
  }));
}

function stripHtml(s) {
  return s.replace(/<[^>]+>/g, '').trim();
}

function friendly(err) {
  const msg = String((err && err.message) || err || '');
  if (/net::|ENOTFOUND|ETIMEDOUT|ECONNRESET|EAI_AGAIN/i.test(msg)) {
    return 'Keine Internetverbindung zu GitHub. Bitte später erneut versuchen.';
  }
  if (/404|latest\.yml|No published versions/i.test(msg)) {
    return 'Auf GitHub wurde noch keine Version veröffentlicht.';
  }
  return 'Die Suche nach Updates hat nicht geklappt.';
}

async function check() {
  if (!autoUpdater) {
    setStatus({ state: 'dev', message: 'Updates gibt es nur in der installierten Version.' });
    return lastStatus;
  }
  try {
    await autoUpdater.checkForUpdates();
  } catch (err) {
    setStatus({ state: 'error', message: friendly(err) });
  }
  return lastStatus;
}

async function download() {
  if (!autoUpdater) return;
  setStatus({ state: 'downloading', percent: 0, version: lastStatus.version });
  try {
    await autoUpdater.downloadUpdate();
  } catch (err) {
    setStatus({ state: 'error', message: friendly(err) });
  }
}

function install() {
  if (!autoUpdater) return;
  // isSilent = true: kein Installationsfenster; isForceRunAfter = true: App danach wieder starten.
  setImmediate(() => autoUpdater.quitAndInstall(true, true));
}

function status() {
  return lastStatus;
}

module.exports = { init, check, download, install, status };
